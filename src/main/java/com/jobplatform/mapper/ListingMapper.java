package com.jobplatform.mapper;

import com.jobplatform.dto.request.ListingRequest;
import com.jobplatform.dto.response.ListingResponse;
import com.jobplatform.model.Listing;
import org.springframework.stereotype.Component;

import java.util.Collections;

@Component
public class ListingMapper {

    public Listing toEntity(ListingRequest request, String companyId, String companyName) {
        return Listing.builder()
                .companyId(companyId)
                .companyName(companyName)
                .title(request.getTitle())
                .description(request.getDescription())
                .sector(request.getSector())
                .requiredSkills(request.getRequiredSkills() != null ? request.getRequiredSkills() : Collections.emptyList())
                .requiredExperienceYears(request.getRequiredExperienceYears())
                .qualifications(request.getQualifications())
                .category(request.getCategory())
                .employmentType(request.getEmploymentType())
                .workMode(request.getWorkMode())
                .officeCity(clean(request.getOfficeCity()))
                .officeCountry(clean(request.getOfficeCountry()))
                .eligibleLocations(cleanList(request.getEligibleLocations()))
                .preferredSkills(cleanList(request.getPreferredSkills()))
                .responsibilities(cleanList(request.getResponsibilities()))
                .experienceRole(clean(request.getExperienceRole()))
                .experienceRequired(request.getExperienceRequired() == null || request.getExperienceRequired())
                .closesAt(request.getClosesAt())
                .build();
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static java.util.List<String> cleanList(java.util.List<String> in) {
        if (in == null) return Collections.emptyList();
        return in.stream().filter(s -> s != null && !s.isBlank()).map(String::trim).distinct()
                .collect(java.util.stream.Collectors.toList());
    }

    public ListingResponse toResponse(Listing listing) {
        return toResponse(listing, false);
    }

    public ListingResponse toResponse(Listing listing, boolean hasExam) {
        return ListingResponse.builder()
                .id(listing.getId())
                .companyId(listing.getCompanyId())
                .companyName(listing.getCompanyName())
                .title(listing.getTitle())
                .description(listing.getDescription())
                .sector(listing.getSector())
                .requiredSkills(listing.getRequiredSkills())
                .requiredExperienceYears(listing.getRequiredExperienceYears())
                .qualifications(listing.getQualifications())
                .status(listing.getStatus())
                .hasExam(hasExam)
                .category(listing.getCategory())
                .employmentType(listing.getEmploymentType())
                .workMode(listing.getWorkMode())
                .officeCity(listing.getOfficeCity())
                .officeCountry(listing.getOfficeCountry())
                .eligibleLocations(listing.getEligibleLocations())
                .preferredSkills(listing.getPreferredSkills())
                .responsibilities(listing.getResponsibilities())
                .experienceRole(listing.getExperienceRole())
                .experienceRequired(listing.isExperienceRequired())
                .closesAt(listing.getClosesAt())
                .structureSource(listing.getStructureSource())
                .createdAt(listing.getCreatedAt())
                .build();
    }
}