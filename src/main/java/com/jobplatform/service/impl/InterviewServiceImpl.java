package com.jobplatform.service.impl;

import com.jobplatform.dto.request.InterviewRequest;
import com.jobplatform.dto.request.RescheduleRequest;
import com.jobplatform.dto.response.InterviewResponse;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.model.Interview;
import com.jobplatform.model.InterviewStatus;
import com.jobplatform.model.NotificationType;
import com.jobplatform.model.User;
import com.jobplatform.repository.InterviewRepository;
import com.jobplatform.repository.UserRepository;
import com.jobplatform.service.InterviewService;
import com.jobplatform.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InterviewServiceImpl implements InterviewService {

    private final InterviewRepository interviewRepository;
    private final ApplicationRepository applicationRepository;
    private final ListingRepository listingRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    @Override
    public InterviewResponse schedule(String companyId, InterviewRequest request) {
        Application application = applicationRepository.findById(request.getApplicationId())
                .orElseThrow(() -> new ResourceNotFoundException("Application not found"));

        Listing listing = listingRepository.findById(application.getListingId())
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found"));

        if (!listing.getCompanyId().equals(companyId)) {
            throw new ResourceNotFoundException("Application not found");
        }

        String seekerName = userRepository.findById(application.getSeekerId())
                .map(User::getName).orElse("Unknown");

        Interview interview = Interview.builder()
                .applicationId(application.getId())
                .listingId(listing.getId())
                .listingTitle(listing.getTitle())
                .companyId(companyId)
                .companyName(listing.getCompanyName())
                .seekerId(application.getSeekerId())
                .seekerName(seekerName)
                .scheduledAt(request.getScheduledAt())
                .durationMinutes(request.getDurationMinutes())
                .meetingLink(request.getMeetingLink())
                .notes(request.getNotes())
                .build();

        interviewRepository.save(interview);

        notificationService.send(
                interview.getSeekerId(),
                NotificationType.INTERVIEW_SCHEDULED,
                "Interview scheduled",
                interview.getCompanyName() + " has scheduled an interview for \u201c" + interview.getListingTitle() + "\u201d",
                "/interviews/my"
        );

        return toResponse(interview);
    }

    @Override
    public List<InterviewResponse> getSeekerInterviews(String seekerId) {
        return interviewRepository.findBySeekerId(seekerId).stream()
                .sorted(Comparator.comparing(Interview::getScheduledAt))
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    public List<InterviewResponse> getCompanyInterviews(String companyId) {
        return interviewRepository.findByCompanyId(companyId).stream()
                .sorted(Comparator.comparing(Interview::getScheduledAt))
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    public List<InterviewResponse> getListingInterviews(String listingId, String companyId) {
        Listing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found"));

        if (!listing.getCompanyId().equals(companyId)) {
            throw new ResourceNotFoundException("Listing not found");
        }

        return interviewRepository.findByListingId(listingId).stream()
                .sorted(Comparator.comparing(Interview::getScheduledAt))
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    public InterviewResponse reschedule(String interviewId, String companyId, RescheduleRequest request) {
        Interview interview = findAndVerifyCompany(interviewId, companyId);

        if (interview.getStatus() != InterviewStatus.SCHEDULED) {
            throw new IllegalStateException("Only scheduled interviews can be rescheduled");
        }

        interview.setScheduledAt(request.getScheduledAt());
        interview.setDurationMinutes(request.getDurationMinutes());
        if (request.getMeetingLink() != null) interview.setMeetingLink(request.getMeetingLink());
        if (request.getNotes() != null) interview.setNotes(request.getNotes());

        interviewRepository.save(interview);

        notificationService.send(
                interview.getSeekerId(),
                NotificationType.INTERVIEW_RESCHEDULED,
                "Your interview for \u201c" + interview.getListingTitle() + "\u201d has been rescheduled.",
                interview.getId(),
                "/interviews/my"
        );

        return toResponse(interview);
    }

    @Override
    public InterviewResponse cancel(String interviewId, String requesterId) {
        Interview interview = interviewRepository.findById(interviewId)
                .orElseThrow(() -> new ResourceNotFoundException("Interview not found"));

        boolean isCompany = interview.getCompanyId().equals(requesterId);
        boolean isSeeker  = interview.getSeekerId().equals(requesterId);

        if (!isCompany && !isSeeker) {
            throw new ResourceNotFoundException("Interview not found");
        }
        if (interview.getStatus() != InterviewStatus.SCHEDULED) {
            throw new IllegalStateException("Only scheduled interviews can be cancelled");
        }

        interview.setStatus(InterviewStatus.CANCELLED);
        interviewRepository.save(interview);

        String notifyId = isCompany ? interview.getSeekerId() : interview.getCompanyId();
        String notifyLink = isCompany ? "/interviews/my" : "/interviews/company";
        notificationService.send(
                notifyId,
                NotificationType.INTERVIEW_CANCELLED,
                "The interview for \u201c" + interview.getListingTitle() + "\u201d has been cancelled.",
                interview.getId(),
                notifyLink
        );

        return toResponse(interview);
    }

    @Override
    public InterviewResponse complete(String interviewId, String companyId) {
        Interview interview = findAndVerifyCompany(interviewId, companyId);
        interview.setStatus(InterviewStatus.COMPLETED);
        interviewRepository.save(interview);
        return toResponse(interview);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Interview findAndVerifyCompany(String interviewId, String companyId) {
        Interview interview = interviewRepository.findById(interviewId)
                .orElseThrow(() -> new ResourceNotFoundException("Interview not found"));
        if (!interview.getCompanyId().equals(companyId)) {
            throw new ResourceNotFoundException("Interview not found");
        }
        return interview;
    }

    private InterviewResponse toResponse(Interview i) {
        return InterviewResponse.builder()
                .id(i.getId())
                .applicationId(i.getApplicationId())
                .listingId(i.getListingId())
                .listingTitle(i.getListingTitle())
                .companyId(i.getCompanyId())
                .companyName(i.getCompanyName())
                .seekerId(i.getSeekerId())
                .seekerName(i.getSeekerName())
                .scheduledAt(i.getScheduledAt())
                .durationMinutes(i.getDurationMinutes())
                .meetingLink(i.getMeetingLink())
                .notes(i.getNotes())
                .status(i.getStatus())
                .createdAt(i.getCreatedAt())
                .build();
    }
}