package com.jobplatform.mapper;

import com.jobplatform.dto.request.CompanyProfileRequest;
import com.jobplatform.dto.response.CompanyProfileResponse;
import com.jobplatform.model.CompanyProfile;
import org.springframework.stereotype.Component;

@Component
public class CompanyProfileMapper {

    public void applyRequest(CompanyProfile profile, CompanyProfileRequest request) {
        profile.setCompanyName(request.getCompanyName());
        profile.setDescription(request.getDescription());
        profile.setWebsite(request.getWebsite());
        profile.setLocation(request.getLocation());
    }

    public CompanyProfileResponse toResponse(CompanyProfile profile) {
        return CompanyProfileResponse.builder()
                .id(profile.getId())
                .userId(profile.getUserId())
                .companyName(profile.getCompanyName())
                .description(profile.getDescription())
                .website(profile.getWebsite())
                .location(profile.getLocation())
                .build();
    }
}
