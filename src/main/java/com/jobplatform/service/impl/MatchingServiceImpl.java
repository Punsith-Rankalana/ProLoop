package com.jobplatform.service.impl;

import com.jobplatform.ai.MatchScorer;
import com.jobplatform.dto.response.MatchedCandidateResponse;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.model.Listing;
import com.jobplatform.model.SeekerProfile;
import com.jobplatform.model.User;
import com.jobplatform.repository.ListingRepository;
import com.jobplatform.repository.SeekerProfileRepository;
import com.jobplatform.repository.UserRepository;
import com.jobplatform.service.MatchingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MatchingServiceImpl implements MatchingService {

    private final ListingRepository listingRepository;
    private final SeekerProfileRepository seekerProfileRepository;
    private final UserRepository userRepository;
    private final MatchScorer matchScorer;

    @Override
    public List<MatchedCandidateResponse> findMatches(String listingId) {
        Listing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found: " + listingId));

        List<SeekerProfile> allSeekers = seekerProfileRepository.findAll();

        // Prefetch user names in one query
        List<String> userIds = allSeekers.stream()
                .map(SeekerProfile::getUserId)
                .collect(Collectors.toList());

        Map<String, User> userMap = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        List<MatchedCandidateResponse> results = new ArrayList<>();

        for (SeekerProfile seeker : allSeekers) {
            MatchScorer.MatchResult match = matchScorer.score(seeker, listing);
            if (match.score() <= 0) {
                continue;
            }

            User user = userMap.get(seeker.getUserId());
            if (user == null) {
                continue;
            }

            results.add(MatchedCandidateResponse.builder()
                    .userId(seeker.getUserId())
                    .name(user.getName())
                    .skills(seeker.getSkills())
                    .matchedSkills(match.matchedSkills())
                    .matchScore(match.score())
                    .yearsOfExperience(seeker.getYearsOfExperience())
                    .githubLink(seeker.getGithubLink())
                    .cvUrl(seeker.getCvUrl())
                    .preferredSectors(seeker.getPreferredSectors())
                    .build());
        }

        results.sort((a, b) -> Integer.compare(b.getMatchScore(), a.getMatchScore()));
        return results;
    }
}
