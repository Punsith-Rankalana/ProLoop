package com.jobplatform.service;

import com.jobplatform.dto.request.RatingRequest;
import com.jobplatform.dto.response.RatingResponse;
import com.jobplatform.dto.response.SeekerRatingSummaryResponse;

public interface RatingService {

    RatingResponse rateSeeker(String reviewerId, RatingRequest request);

    SeekerRatingSummaryResponse getSeekerRatings(String seekerId);
}