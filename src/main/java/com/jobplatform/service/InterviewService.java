package com.jobplatform.service;

import com.jobplatform.dto.request.InterviewRequest;
import com.jobplatform.dto.request.RescheduleRequest;
import com.jobplatform.dto.response.InterviewResponse;

import java.util.List;

public interface InterviewService {

    InterviewResponse schedule(String companyId, InterviewRequest request);

    List<InterviewResponse> getSeekerInterviews(String seekerId);

    List<InterviewResponse> getCompanyInterviews(String companyId);

    List<InterviewResponse> getListingInterviews(String listingId, String companyId);

    InterviewResponse reschedule(String interviewId, String companyId, RescheduleRequest request);

    InterviewResponse cancel(String interviewId, String requesterId);

    InterviewResponse complete(String interviewId, String companyId);
}