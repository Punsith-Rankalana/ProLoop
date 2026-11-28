package com.jobplatform.service.impl;

import com.jobplatform.ai.EmbeddingIndexService;
import com.jobplatform.dto.request.ListingRequest;
import com.jobplatform.dto.response.ListingResponse;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.mapper.ListingMapper;
import com.jobplatform.model.Listing;
import com.jobplatform.model.ListingStatus;
import com.jobplatform.model.Sector;
import com.jobplatform.repository.CompanyProfileRepository;
import com.jobplatform.repository.ExamRepository;
import com.jobplatform.repository.ListingRepository;
import com.jobplatform.service.ListingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ListingServiceImpl implements ListingService {

    private final ListingRepository listingRepository;
    private final CompanyProfileRepository companyProfileRepository;
    private final ExamRepository examRepository;
    private final ListingMapper listingMapper;
    private final EmbeddingIndexService embeddingIndexService;

    @Override
    public ListingResponse createListing(String companyId, ListingRequest request) {
        String companyName = companyProfileRepository.findByUserId(companyId)
                .map(p -> p.getCompanyName() != null ? p.getCompanyName() : "")
                .orElse("");

        Listing listing = listingMapper.toEntity(request, companyId, companyName);
        embeddingIndexService.refresh(listing); // best effort, never blocks the save
        listingRepository.save(listing);
        return listingMapper.toResponse(listing, false);
    }

    @Override
    public List<ListingResponse> getCompanyListings(String companyId) {
        return listingRepository.findByCompanyId(companyId).stream()
                .map(l -> listingMapper.toResponse(l, examRepository.findByListingId(l.getId()).isPresent()))
                .collect(Collectors.toList());
    }

    @Override
    public List<ListingResponse> getOpenListings(Sector sector) {
        List<Listing> listings = sector != null
                ? listingRepository.findBySectorAndStatus(sector, ListingStatus.OPEN)
                : listingRepository.findByStatus(ListingStatus.OPEN);

        return listings.stream()
                .map(l -> listingMapper.toResponse(l, examRepository.findByListingId(l.getId()).isPresent()))
                .collect(Collectors.toList());
    }

    @Override
    public ListingResponse getListing(String listingId) {
        Listing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found: " + listingId));
        boolean hasExam = examRepository.findByListingId(listingId).isPresent();
        return listingMapper.toResponse(listing, hasExam);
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
        boolean hasExam = examRepository.findByListingId(listingId).isPresent();
        return listingMapper.toResponse(listing, hasExam);
    }
}
