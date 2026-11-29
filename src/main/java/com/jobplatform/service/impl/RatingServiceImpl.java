package com.jobplatform.service.impl;

import com.jobplatform.dto.request.RatingRequest;
import com.jobplatform.dto.response.RatingResponse;
import com.jobplatform.dto.response.SeekerRatingSummaryResponse;
import com.jobplatform.exception.AlreadyRatedException;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.model.*;
import com.jobplatform.repository.InterviewRepository;
import com.jobplatform.repository.RatingRepository;
import com.jobplatform.repository.UserRepository;
import com.jobplatform.service.NotificationService;
import com.jobplatform.service.RatingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RatingServiceImpl implements RatingService {

    private final RatingRepository ratingRepository;
    private final InterviewRepository interviewRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    @Override
    public RatingResponse rateSeeker(String reviewerId, RatingRequest request) {
        Interview interview = interviewRepository.findById(request.getInterviewId())
                .orElseThrow(() -> new ResourceNotFoundException("Interview not found"));

        if (!interview.getCompanyId().equals(reviewerId)) {
            throw new ResourceNotFoundException("Interview not found");
        }

        if (interview.getStatus() != InterviewStatus.COMPLETED) {
            throw new IllegalStateException("Can only rate seekers after completing an interview");
        }

        if (ratingRepository.existsByInterviewIdAndReviewerId(interview.getId(), reviewerId)) {
            throw new AlreadyRatedException("You have already rated this candidate for this interview");
        }

        String reviewerName = userRepository.findById(reviewerId)
                .map(User::getName).orElse("Unknown");

        Rating rating = Rating.builder()
                .interviewId(interview.getId())
                .reviewerId(reviewerId)
                .reviewerName(reviewerName)
                .seekerId(interview.getSeekerId())
                .listingId(interview.getListingId())
                .listingTitle(interview.getListingTitle())
                .score(request.getScore())
                .comment(request.getComment())
                .build();

        ratingRepository.save(rating);

        notificationService.send(
                rating.getSeekerId(),
                NotificationType.RATING_RECEIVED,
                reviewerName + " gave you " + request.getScore() + "\u2605 for \u201c" + interview.getListingTitle() + "\u201d",
                rating.getId(),
                "/ratings/my"
        );

        return toResponse(rating);
    }

    @Override
    public SeekerRatingSummaryResponse getSeekerRatings(String seekerId) {
        List<Rating> ratings = ratingRepository.findBySeekerId(seekerId);

        double average = ratings.isEmpty() ? 0.0
                : ratings.stream().mapToInt(Rating::getScore).average().orElse(0.0);

        // Round to 1 decimal place
        average = Math.round(average * 10.0) / 10.0;

        List<RatingResponse> responses = ratings.stream()
                .sorted((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()))
                .map(this::toResponse)
                .collect(Collectors.toList());

        return SeekerRatingSummaryResponse.builder()
                .seekerId(seekerId)
                .averageScore(average)
                .totalRatings(ratings.size())
                .ratings(responses)
                .build();
    }

    private RatingResponse toResponse(Rating r) {
        return RatingResponse.builder()
                .id(r.getId())
                .interviewId(r.getInterviewId())
                .reviewerId(r.getReviewerId())
                .reviewerName(r.getReviewerName())
                .seekerId(r.getSeekerId())
                .listingId(r.getListingId())
                .listingTitle(r.getListingTitle())
                .score(r.getScore())
                .comment(r.getComment())
                .createdAt(r.getCreatedAt())
                .build();
    }
}