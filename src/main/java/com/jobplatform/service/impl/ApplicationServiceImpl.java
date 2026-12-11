package com.jobplatform.service.impl;

import com.jobplatform.cv.ApplicationAnalysisService;
import com.jobplatform.listing.ListingRules;
import com.jobplatform.cv.CvVersionService;
import com.jobplatform.cv.ScoreStatus;
import com.jobplatform.dto.request.ApplicationRequest;
import com.jobplatform.dto.request.ApplicationStatusRequest;
import com.jobplatform.dto.response.ApplicationResponse;
import com.jobplatform.exception.AlreadyAppliedException;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.model.*;
import com.jobplatform.repository.*;
import com.jobplatform.service.ApplicationService;
import com.jobplatform.service.NotificationService;
import com.jobplatform.dto.response.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ApplicationServiceImpl implements ApplicationService {

    private static final int MAX_PAGE_SIZE = 50;

    private final ApplicationRepository applicationRepository;
    private final ListingRepository listingRepository;
    private final SeekerProfileRepository seekerProfileRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final CvVersionService cvVersionService;
    private final ApplicationAnalysisService analysisService;

    @Override
    public ApplicationResponse apply(String seekerId, ApplicationRequest request) {
        Listing listing = listingRepository.findById(request.getListingId())
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found"));

        // The same rule as browsing and recommendations: closed by status OR past its closing time. Enforced here, on the server,
        // so an old listing page left open in a browser cannot be used to apply after the deadline.
        if (!ListingRules.isOpen(listing.getStatus(), listing.getOpenUntil(), listing.getClosesAt(), java.time.Instant.now())) {
            throw new ResourceNotFoundException("Listing is no longer accepting applications");
        }

        if (applicationRepository.existsByListingIdAndSeekerId(listing.getId(), seekerId)) {
            throw new AlreadyAppliedException("You have already applied to this listing");
        }

        SeekerProfile seekerProfile = seekerProfileRepository.findByUserId(seekerId)
                .orElse(SeekerProfile.builder().userId(seekerId).build());

        // The seeker picks (or, with no CVs yet, gets a snapshot of) a CV version. The application keeps that reference for good.
        CvVersion cv = cvVersionService.resolveForApplication(seekerId, request.getCvVersionId(), seekerProfile);

        Application application = Application.builder()
                .listingId(listing.getId())
                .companyId(listing.getCompanyId())
                .seekerId(seekerId)
                .coverNote(request.getCoverNote())
                .matchScore(0)
                .cvFileKey(cv.getFileKey())
                .cvOriginalName(cv.getOriginalName())
                .cvVersionId(cv.getId())
                .cvVersionNumber(cv.getVersion())
                .scoreStatus(ScoreStatus.PENDING_CV.name())
                .scoreCriteriaVersion(listing.getCriteriaVersion())
                .build();

        applicationRepository.save(application);
        // Scores a builder CV at once; an uploaded CV stays PENDING_CV until it has been read. Never fails the application.
        analysisService.analyse(application);
        application = applicationRepository.findById(application.getId()).orElse(application);

        String seekerName = userRepository.findById(seekerId).map(User::getName).orElse("A candidate");
        notificationService.send(
                listing.getCompanyId(),
                NotificationType.APPLICATION_RECEIVED,
                seekerName + " applied for \u201c" + listing.getTitle() + "\u201d",
                application.getId(),
                "/listings/" + listing.getId() + "/applications"
        );

        User seeker = userRepository.findById(seekerId).orElse(null);
        return buildResponse(application, listing, seekerProfile, seeker, false);
    }

    @Override
    public List<ApplicationResponse> getMyApplications(String seekerId) {
        List<Application> applications = applicationRepository.findBySeekerId(seekerId);
        if (applications.isEmpty()) return Collections.emptyList();

        Map<String, Listing> listingMap = listingRepository
                .findAllById(applications.stream().map(Application::getListingId).collect(Collectors.toList()))
                .stream().collect(Collectors.toMap(Listing::getId, Function.identity()));

        SeekerProfile seekerProfile = seekerProfileRepository.findByUserId(seekerId).orElse(null);
        User seeker = userRepository.findById(seekerId).orElse(null);

        return applications.stream()
                .map(app -> buildResponse(app, listingMap.get(app.getListingId()), seekerProfile, seeker, false))
                .sorted((a, b) -> b.getAppliedAt().compareTo(a.getAppliedAt()))
                .collect(Collectors.toList());
    }

    @Override
    public PageResponse<ApplicationResponse> getListingApplications(String listingId, String companyId, int page, int size) {
        Listing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found"));

        if (!listing.getCompanyId().equals(companyId)) {
            throw new ResourceNotFoundException("Listing not found");
        }

        int safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        int safePage = Math.max(0, page);
        // "id" last makes the order total, so rows never repeat or vanish between pages.
        Sort stable = Sort.by(Sort.Order.asc("statusRank"), Sort.Order.desc("matchScore"),
                Sort.Order.asc("appliedAt"), Sort.Order.asc("id"));
        Page<Application> result = applicationRepository.findByListingId(listingId, PageRequest.of(safePage, safeSize, stable));

        List<Application> applications = result.getContent();
        List<ApplicationResponse> items = new ArrayList<>();
        if (!applications.isEmpty()) {
            List<String> seekerIds = applications.stream()
                    .map(Application::getSeekerId).distinct().collect(Collectors.toList());

            Map<String, SeekerProfile> profileMap = seekerProfileRepository.findByUserIdIn(seekerIds).stream()
                    .collect(Collectors.toMap(SeekerProfile::getUserId, Function.identity(), (a, b) -> a));
            Map<String, User> userMap = userRepository.findAllById(seekerIds).stream()
                    .collect(Collectors.toMap(User::getId, Function.identity()));

            for (Application app : applications) {
                items.add(buildResponse(app, listing, profileMap.get(app.getSeekerId()), userMap.get(app.getSeekerId()), true));
            }
        }

        return PageResponse.<ApplicationResponse>builder()
                .items(items)
                .page(result.getNumber())
                .size(result.getSize())
                .totalItems(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .hasMore(result.hasNext())
                .build();
    }

    @Override
    public ApplicationResponse updateStatus(String applicationId, String companyId, ApplicationStatusRequest request) {
        Application application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found"));

        Listing listing = listingRepository.findById(application.getListingId())
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found"));

        if (!listing.getCompanyId().equals(companyId)) {
            throw new ResourceNotFoundException("Application not found");
        }

        application.setStatus(request.getStatus());
        application.setStatusRank(rankOf(request.getStatus()));
        applicationRepository.save(application);

        if (request.getStatus() == ApplicationStatus.SHORTLISTED) {
            notificationService.send(
                    application.getSeekerId(),
                    NotificationType.APPLICATION_SHORTLISTED,
                    "You\u2019ve been shortlisted for \u201c" + listing.getTitle() + "\u201d \uD83C\uDF89",
                    application.getId(),
                    "/applications/my"
            );
        } else if (request.getStatus() == ApplicationStatus.REJECTED) {
            notificationService.send(
                    application.getSeekerId(),
                    NotificationType.APPLICATION_REJECTED,
                    "Your application to \u201c" + listing.getTitle() + "\u201d was not progressed.",
                    application.getId(),
                    "/applications/my"
            );
        }

        SeekerProfile seekerProfile = seekerProfileRepository.findByUserId(application.getSeekerId()).orElse(null);
        User seeker = userRepository.findById(application.getSeekerId()).orElse(null);
        return buildResponse(application, listing, seekerProfile, seeker, true);
    }

    @Override
    public boolean hasApplied(String seekerId, String listingId) {
        return applicationRepository.existsByListingIdAndSeekerId(listingId, seekerId);
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    static int rankOf(ApplicationStatus status) {
        return switch (status) {
            case SHORTLISTED -> 0;
            case PENDING -> 1;
            case REJECTED -> 2;
        };
    }

    /** @param forCompany only the owning company's view gets a link to the submitted CV. */
    private ApplicationResponse buildResponse(Application app, Listing listing,
                                              SeekerProfile seekerProfile, User seeker, boolean forCompany) {
        // What the recruiter sees comes from the versions, not just the stored word: a score for old criteria is never "current".
        ScoreStatus effective = ScoreStatus.effective(app.getScoreStatus(), app.getScoreCriteriaVersion(),
                listing == null ? 0 : listing.getCriteriaVersion(), app.getScoreScoringVersion(),
                com.jobplatform.cv.AnalysisBuilder.SCORING_VERSION);
        ApplicationResponse.ApplicationResponseBuilder builder = ApplicationResponse.builder()
                .id(app.getId())
                .status(app.getStatus())
                .coverNote(app.getCoverNote())
                .matchScore(app.getMatchScore())
                .scoreStatus(effective.name())
                .currentMatchScore(effective.comparable() ? app.getMatchScore() : null)
                .olderScore(effective == ScoreStatus.LEGACY ? app.getMatchScore() : null)
                .cvVersionNumber(app.getCvVersionNumber())
                .matchedSkills(app.getMatchedSkills())
                .appliedAt(app.getAppliedAt());

        if (listing != null) {
            builder.listingId(listing.getId())
                    .listingTitle(listing.getTitle())
                    .listingSector(listing.getSector())
                    .companyName(listing.getCompanyName())
                    .listingRequiredSkills(listing.getRequiredSkills());
        }

        if (seeker != null) {
            builder.seekerId(seeker.getId()).seekerName(seeker.getName());
        }

        if (seekerProfile != null) {
            builder.seekerSkills(seekerProfile.getSkills())
                    .yearsOfExperience(seekerProfile.getYearsOfExperience())
                    .githubLink(seekerProfile.getGithubLink());
        }
        if (forCompany && app.getCvFileKey() != null) {
            builder.cvUrl("/cv/application/" + app.getId());
        }

        return builder.build();
    }
}
