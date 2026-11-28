package com.jobplatform.service.impl;

import com.jobplatform.dto.request.CompanyProfileRequest;
import com.jobplatform.dto.response.CompanyProfileResponse;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.mapper.CompanyProfileMapper;
import com.jobplatform.model.CompanyProfile;
import com.jobplatform.model.Role;
import com.jobplatform.repository.CompanyProfileRepository;
import com.jobplatform.service.ProfileService;
import com.jobplatform.service.RoleProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Set;

@Service
@RequiredArgsConstructor
public class CompanyProfileServiceImpl
        implements ProfileService<CompanyProfileResponse, CompanyProfileRequest>, RoleProfileService {

    private final CompanyProfileRepository companyProfileRepository;
    private final CompanyProfileMapper companyProfileMapper;

    @Override
    public CompanyProfileResponse createOrUpdateProfile(String userId, CompanyProfileRequest request) {
        CompanyProfile profile = companyProfileRepository.findByUserId(userId)
                .orElse(CompanyProfile.builder().userId(userId).build());

        companyProfileMapper.applyRequest(profile, request);
        companyProfileRepository.save(profile);
        return companyProfileMapper.toResponse(profile);
    }

    @Override
    public CompanyProfileResponse getProfile(String userId) {
        CompanyProfile profile = companyProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Company profile not found for user: " + userId));
        return companyProfileMapper.toResponse(profile);
    }

    @Override
    public Set<Role> getSupportedRoles() {
        return Set.of(Role.COMPANY);
    }

    @Override
    public Object getProfileByUserId(String userId) {
        return getProfile(userId);
    }
}
