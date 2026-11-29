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
                .build();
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
                .createdAt(listing.getCreatedAt())
                .build();
    }
}