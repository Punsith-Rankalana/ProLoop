package com.jobplatform.service.impl;

import com.jobplatform.cv.AnalysisBuilder;
import com.jobplatform.cv.ScoreStatus;
import com.jobplatform.dto.response.MatchedCandidateResponse;
import com.jobplatform.dto.response.RankedApplicantsPage;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.model.Application;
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
    public RankedApplicantsPage findMatches(String listingId, String companyId, String group, int page, int size) {
        Listing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found: " + listingId));
        if (companyId == null || !companyId.equals(listing.getCompanyId())) {
            throw new ResourceNotFoundException("Listing not found: " + listingId);
        }

        int criteria = listing.getCriteriaVersion();
        int scoring = AnalysisBuilder.SCORING_VERSION;
        boolean ranked = !"unranked".equalsIgnoreCase(group);
        int safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        int safePage = Math.max(0, page);

        // The database decides who is in the current ranking: ready, same criteria version, same scoring version.
        Page<Application> result = ranked
                ? applicationRepository.findRanked(listingId, criteria, scoring, PageRequest.of(safePage, safeSize,
                Sort.by(Sort.Order.desc("matchScore"), Sort.Order.asc("appliedAt"), Sort.Order.asc("id"))))
                : applicationRepository.findNotRanked(listingId, criteria, scoring, PageRequest.of(safePage, safeSize,
                Sort.by(Sort.Order.asc("statusRank"), Sort.Order.asc("appliedAt"), Sort.Order.asc("id"))));

        List<MatchedCandidateResponse> items = new ArrayList<>();
        if (result.hasContent()) {
            List<String> seekerIds = result.getContent().stream().map(Application::getSeekerId).distinct().collect(Collectors.toList());
            Map<String, SeekerProfile> profiles = seekerProfileRepository.findByUserIdIn(seekerIds).stream()
                    .collect(Collectors.toMap(SeekerProfile::getUserId, Function.identity(), (a, b) -> a));
            Map<String, User> users = userRepository.findAllById(seekerIds).stream()
                    .collect(Collectors.toMap(User::getId, Function.identity()));

            int position = safePage * safeSize;
            for (Application app : result.getContent()) {
                User user = users.get(app.getSeekerId());
                if (user == null) continue;
                position++;
                items.add(row(app, user, profiles.get(app.getSeekerId()), listing, ranked ? position : null));
            }
        }

        long rankedTotal = ranked ? result.getTotalElements() : applicationRepository.countRanked(listingId, criteria, scoring);
        long unrankedTotal = ranked ? applicationRepository.countNotRanked(listingId, criteria, scoring) : result.getTotalElements();
        return new RankedApplicantsPage(ranked ? "ranked" : "unranked", items, result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages(), result.hasNext(), rankedTotal, unrankedTotal, criteria, scoring);
    }

    private MatchedCandidateResponse row(Application app, User user, SeekerProfile profile, Listing listing, Integer rank) {
        ScoreStatus status = ScoreStatus.effective(app.getScoreStatus(), app.getScoreCriteriaVersion(), listing.getCriteriaVersion(),
                app.getScoreScoringVersion(), AnalysisBuilder.SCORING_VERSION);
        boolean inRanking = rank != null;
        return MatchedCandidateResponse.builder()
                .applicationId(app.getId())
                .status(app.getStatus())
                .userId(app.getSeekerId())
                .name(user.getName())
                .skills(profile == null ? null : profile.getSkills())
                .yearsOfExperience(profile == null ? 0 : profile.getYearsOfExperience())
                .githubLink(profile == null ? null : profile.getGithubLink())
                .preferredSectors(profile == null ? null : profile.getPreferredSectors())
                .hasCv(app.getCvFileKey() != null)
                .cvVersionNumber(app.getCvVersionNumber() > 0 ? app.getCvVersionNumber() : null)
                .rank(rank)
                .ranked(inRanking)
                .scoreStatus(inRanking ? (status == ScoreStatus.NEEDS_REVIEW ? "NEEDS_REVIEW" : "CURRENT") : (status.comparable() ? ScoreStatus.PENDING_REFRESH.name() : status.name()))
                .matchScore(inRanking ? app.getMatchScore() : null)
                .matchedSkills(inRanking ? app.getMatchedSkills() : null)
                .olderScore(!inRanking && status == ScoreStatus.LEGACY ? app.getMatchScore() : null)
                .scoreCriteriaVersion(app.getScoreCriteriaVersion())
                .listingCriteriaVersion(listing.getCriteriaVersion())
                .build();
    }
}
