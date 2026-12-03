package com.jobplatform.service.impl;

import com.jobplatform.ai.EmbeddingIndexService;
import com.jobplatform.dto.request.SeekerProfileRequest;
import com.jobplatform.dto.response.SeekerProfileResponse;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.mapper.SeekerProfileMapper;
import com.jobplatform.model.Role;
import com.jobplatform.model.SeekerProfile;
import com.jobplatform.repository.SeekerProfileRepository;
import com.jobplatform.service.ProfileService;
import com.jobplatform.service.RoleProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Set;

@Service
@RequiredArgsConstructor
public class SeekerProfileServiceImpl
        implements ProfileService<SeekerProfileResponse, SeekerProfileRequest>, RoleProfileService {

    private final SeekerProfileRepository seekerProfileRepository;
    private final SeekerProfileMapper seekerProfileMapper;
    private final EmbeddingIndexService embeddingIndexService;

    @Override
    public SeekerProfileResponse createOrUpdateProfile(String userId, SeekerProfileRequest request) {
        SeekerProfile profile = seekerProfileRepository.findByUserId(userId)
                .orElse(SeekerProfile.builder().userId(userId).build());

        seekerProfileMapper.applyRequest(profile, request);
        embeddingIndexService.refresh(profile); // best effort; skipped if the text did not change
        seekerProfileRepository.save(profile);
        return seekerProfileMapper.toResponse(profile);
    }

    @Override
    public SeekerProfileResponse getProfile(String userId) {
        SeekerProfile profile = seekerProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Seeker profile not found for user: " + userId));
        return seekerProfileMapper.toResponse(profile);
    }

    public SeekerProfileResponse attachCv(String userId, String cvFileKey, String originalName) {
        SeekerProfile profile = seekerProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Seeker profile not found for user: " + userId));
        profile.setCvFileKey(cvFileKey);
        profile.setCvOriginalName(originalName);
        profile.setCvUrl(null);
        seekerProfileRepository.save(profile);
        return seekerProfileMapper.toResponse(profile);
    }

    @Override
    public Set<Role> getSupportedRoles() {
        return Set.of(Role.STUDENT, Role.FREELANCER);
    }

    @Override
    public Object getProfileByUserId(String userId) {
        return getProfile(userId);
    }
}
