package com.jobplatform.service.impl;

import com.jobplatform.dto.request.ListingRequest;
import com.jobplatform.dto.response.ListingResponse;
import com.jobplatform.exception.InvalidRequestException;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.listing.ListingStructurer;
import com.jobplatform.mapper.ListingMapper;
import com.jobplatform.model.Listing;
import com.jobplatform.model.WorkMode;
import com.jobplatform.model.ListingStatus;
import com.jobplatform.model.Sector;
import com.jobplatform.repository.CompanyProfileRepository;
import com.jobplatform.repository.ExamRepository;
import com.jobplatform.repository.ListingRepository;
import com.jobplatform.service.ListingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ListingServiceImpl implements ListingService {

    private final ListingRepository listingRepository;
    private final CompanyProfileRepository companyProfileRepository;
    private final ExamRepository examRepository;
    private final ListingMapper listingMapper;
    private final com.jobplatform.cv.ApplicationAnalysisService analysisService;
    private final org.springframework.data.mongodb.core.MongoTemplate mongo;

    @Override
    public ListingResponse createListing(String companyId, ListingRequest request) {
        String companyName = companyProfileRepository.findByUserId(companyId)
                .map(p -> p.getCompanyName() != null ? p.getCompanyName() : "")
                .orElse("");

        validate(request);
        Listing listing = listingMapper.toEntity(request, companyId, companyName);
        applyStructure(listing, request);
        // No embedding call here: a listing saves and matches without any AI request.
        listingRepository.save(listing);
        return listingMapper.toResponse(listing, false);
    }

    private static void validate(ListingRequest r) {
        if ((r.getWorkMode() == WorkMode.ON_SITE || r.getWorkMode() == WorkMode.HYBRID)
                && (isBlank(r.getOfficeCity()) || isBlank(r.getOfficeCountry()))) {
            throw new InvalidRequestException("Office city and country are required for on-site and hybrid roles");
        }
        if (r.getClosesAt() != null && !r.getClosesAt().isAfter(Instant.now())) {
            throw new InvalidRequestException("The application deadline must be in the future");
        }
        if (r.getStructureSource() != null && !List.of("MANUAL", "AI_ASSISTED").contains(r.getStructureSource())) {
            throw new InvalidRequestException("Unknown structureSource");
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    /** Derives skill ids, role families, the input fingerprint and the expiry used by indexed queries. */
    private static void applyStructure(Listing listing, ListingRequest request) {
        ListingStructurer.Structure s = ListingStructurer.structure(
                listing.getTitle(), listing.getExperienceRole(), listing.getRequiredSkills(), listing.getPreferredSkills());
        listing.setRequiredSkillIds(s.requiredSkillIds());
        listing.setPreferredSkillIds(s.preferredSkillIds());
        listing.setRoleFamilyIds(s.roleFamilyIds());
        listing.setOpenUntil(listing.getClosesAt() != null ? listing.getClosesAt() : ListingStructurer.NO_DEADLINE);
        listing.setStructureVersion(1);
        boolean ai = "AI_ASSISTED".equals(request.getStructureSource());
        listing.setStructureSource(ai ? "AI_ASSISTED" : "MANUAL");
        listing.setExtractionSchemaVersion(ai ? ListingStructurer.EXTRACTION_SCHEMA_VERSION : 0);
        listing.setInputFingerprint(ListingStructurer.fingerprint(
                ListingStructurer.normaliseText(listing.getTitle()),
                ListingStructurer.normaliseText(listing.getDescription()),
                String.join(",", s.requiredSkillIds()), String.join(",", s.preferredSkillIds()),
                String.valueOf(listing.getRequiredExperienceYears()), listing.getExperienceRole(),
                String.valueOf(listing.isExperienceRequired()),
                String.valueOf(listing.getWorkMode()), String.valueOf(listing.getEmploymentType()),
                String.valueOf(listing.getSector()), String.valueOf(listing.getCategory()),
                String.join(",", listing.getEligibleLocations()), String.valueOf(listing.getOfficeCity()),
                String.valueOf(listing.getOfficeCountry()), String.join("|", listing.getResponsibilities())));
    }

    @Override
    public List<ListingResponse> getCompanyListings(String companyId) {
        List<Listing> own = listingRepository.findByCompanyId(companyId);
        java.util.Set<String> withExam = listingsWithExam(own);
        return own.stream().map(l -> listingMapper.toResponse(l, withExam.contains(l.getId()))).collect(Collectors.toList());
    }

    private static final int DEFAULT_PAGE = 10;
    private static final int MAX_PAGE = 50;

    @Override
    public com.jobplatform.dto.response.CursorPageResponse<ListingResponse> browseOpenListings(Sector sector, String search, String cursor, int size) {
        int pageSize = size <= 0 ? DEFAULT_PAGE : Math.min(size, MAX_PAGE);
        com.jobplatform.listing.ListingCursor position = com.jobplatform.listing.ListingCursor.decode(cursor);
        org.springframework.data.mongodb.core.query.Query query = com.jobplatform.listing.ListingBrowseQuery.build(
                sector, search, position, pageSize, java.time.Instant.now());

        List<Listing> rows = mongo.find(query, Listing.class);
        boolean hasMore = rows.size() > pageSize;
        List<Listing> page = hasMore ? rows.subList(0, pageSize) : rows;

        java.util.Set<String> withExam = listingsWithExam(page); // one lookup for the whole page, not one per listing
        List<ListingResponse> items = page.stream().map(l -> listingMapper.toResponse(l, withExam.contains(l.getId()))).collect(Collectors.toList());
        String next = null;
        if (hasMore && !page.isEmpty()) {
            Listing last = page.get(page.size() - 1);
            next = new com.jobplatform.listing.ListingCursor(last.getCreatedAt().toEpochMilli(), last.getId()).encode();
        }
        return new com.jobplatform.dto.response.CursorPageResponse<>(items, next, hasMore, pageSize);
    }

    /** Which of these listings have an exam, with a single query. */
    private java.util.Set<String> listingsWithExam(List<Listing> listings) {
        if (listings.isEmpty()) return java.util.Set.of();
        return examRepository.findListingIdsByListingIdIn(listings.stream().map(Listing::getId).collect(Collectors.toList()))
                .stream().map(com.jobplatform.model.Exam::getListingId).collect(Collectors.toSet());
    }

    @Override
    public ListingResponse getListing(String listingId) {
        Listing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found: " + listingId));
        boolean hasExam = examRepository.existsByListingId(listingId);
        return listingMapper.toResponse(listing, hasExam);
    }

    @Override
    public ListingResponse updateListing(String companyId, String listingId, ListingRequest request) {
        Listing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found: " + listingId));
        if (!listing.getCompanyId().equals(companyId)) {
            throw new ResourceNotFoundException("Listing not found: " + listingId);
        }
        if (listing.getStatus() != ListingStatus.OPEN) {
            throw new InvalidRequestException("Only open listings can be edited");
        }
        validate(request);

        String before = listing.getInputFingerprint();
        Listing edited = listingMapper.toEntity(request, listing.getCompanyId(), listing.getCompanyName());
        copyEditable(listing, edited);
        applyStructure(listing, request);

        // Same criteria: nothing to recalculate. Changed criteria: new version, and every applicant is re-scored against it.
        boolean criteriaChanged = before == null || !before.equals(listing.getInputFingerprint());
        if (criteriaChanged) {
            listing.setCriteriaVersion(listing.getCriteriaVersion() + 1);
        }
        listingRepository.save(listing);
        if (criteriaChanged) {
            analysisService.refreshForListing(listingId);
        }
        return listingMapper.toResponse(listing, examRepository.existsByListingId(listingId));
    }

    private static void copyEditable(Listing target, Listing source) {
        target.setTitle(source.getTitle());
        target.setDescription(source.getDescription());
        target.setSector(source.getSector());
        target.setRequiredSkills(source.getRequiredSkills());
        target.setRequiredExperienceYears(source.getRequiredExperienceYears());
        target.setQualifications(source.getQualifications());
        target.setCategory(source.getCategory());
        target.setEmploymentType(source.getEmploymentType());
        target.setWorkMode(source.getWorkMode());
        target.setOfficeCity(source.getOfficeCity());
        target.setOfficeCountry(source.getOfficeCountry());
        target.setEligibleLocations(source.getEligibleLocations());
        target.setPreferredSkills(source.getPreferredSkills());
        target.setResponsibilities(source.getResponsibilities());
        target.setExperienceRole(source.getExperienceRole());
        target.setExperienceRequired(source.isExperienceRequired());
        target.setClosesAt(source.getClosesAt());
    }

    @Override
    public ListingResponse closeListing(String listingId, String companyId) {
        Listing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found: " + listingId));

        if (!listing.getCompanyId().equals(companyId)) {
            throw new ResourceNotFoundException("Listing not found: " + listingId);
        }

        listing.setStatus(ListingStatus.CLOSED);
        listingRepository.save(listing);
        boolean hasExam = examRepository.existsByListingId(listingId);
        return listingMapper.toResponse(listing, hasExam);
    }
}
