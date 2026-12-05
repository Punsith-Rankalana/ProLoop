package com.jobplatform.service.impl;

import com.jobplatform.dto.response.MatchedCandidateResponse;
import com.jobplatform.dto.response.PageResponse;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.model.Application;
import com.jobplatform.model.ApplicationStatus;
import com.jobplatform.model.Listing;
import com.jobplatform.model.SeekerProfile;
import com.jobplatform.model.User;
import com.jobplatform.repository.ApplicationRepository;
import com.jobplatform.repository.ListingRepository;
import com.jobplatform.repository.SeekerProfileRepository;
import com.jobplatform.repository.UserRepository;
import com.jobplatform.service.MatchingService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MatchingServiceImpl implements MatchingService {

    private static final int MAX_PAGE_SIZE = 50;

    private final ListingRepository listingRepository;
    private final ApplicationRepository applicationRepository;
    private final SeekerProfileRepository seekerProfileRepository;
    private final UserRepository userRepository;

    @Override
    public PageResponse<MatchedCandidateResponse> findMatches(String listingId, String companyId, int page, int size) {
        Listing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found: " + listingId));
        if (companyId == null || !companyId.equals(listing.getCompanyId())) {
            throw new ResourceNotFoundException("Listing not found: " + listingId);
        }

        int safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        Sort stable = Sort.by(Sort.Order.desc("matchScore"), Sort.Order.asc("appliedAt"), Sort.Order.asc("id"));
        Page<Application> result = applicationRepository.findByListingIdAndStatusNot(
                listingId, ApplicationStatus.REJECTED, PageRequest.of(Math.max(0, page), safeSize, stable));

        List<MatchedCandidateResponse> items = new ArrayList<>();
        if (result.hasContent()) {
            List<String> seekerIds = result.getContent().stream()
                    .map(Application::getSeekerId).distinct().collect(Collectors.toList());
            Map<String, SeekerProfile> profiles = seekerProfileRepository.findByUserIdIn(seekerIds).stream()
                    .collect(Collectors.toMap(SeekerProfile::getUserId, Function.identity(), (a, b) -> a));
            Map<String, User> users = userRepository.findAllById(seekerIds).stream()
                    .collect(Collectors.toMap(User::getId, Function.identity()));

            for (Application app : result.getContent()) {
                User user = users.get(app.getSeekerId());
                if (user == null) continue;
                SeekerProfile profile = profiles.get(app.getSeekerId());
                items.add(MatchedCandidateResponse.builder()
                        .applicationId(app.getId())
                        .status(app.getStatus())
                        .userId(app.getSeekerId())
                        .name(user.getName())
                        .skills(profile == null ? null : profile.getSkills())
                        .matchedSkills(app.getMatchedSkills())
                        .matchScore(app.getMatchScore())
                        .yearsOfExperience(profile == null ? 0 : profile.getYearsOfExperience())
                        .githubLink(profile == null ? null : profile.getGithubLink())
                        .hasCv(app.getCvFileKey() != null)
                        .preferredSectors(profile == null ? null : profile.getPreferredSectors())
                        .build());
            }
        }

        return PageResponse.<MatchedCandidateResponse>builder()
                .items(items)
                .page(result.getNumber())
                .size(result.getSize())
                .totalItems(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .hasMore(result.hasNext())
                .build();
    }
}
