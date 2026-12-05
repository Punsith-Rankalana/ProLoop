package com.jobplatform.service;

import com.jobplatform.dto.request.ApplicationRequest;
import com.jobplatform.dto.request.ApplicationStatusRequest;
import com.jobplatform.dto.response.ApplicationResponse;
import com.jobplatform.dto.response.PageResponse;

import java.util.List;

public interface ApplicationService {

    ApplicationResponse apply(String seekerId, ApplicationRequest request);

    List<ApplicationResponse> getMyApplications(String seekerId);

    /** Page of applicants for a vacancy the company owns. Order: shortlisted first, then score, then applied time, then id. */
    PageResponse<ApplicationResponse> getListingApplications(String listingId, String companyId, int page, int size);

    ApplicationResponse updateStatus(String applicationId, String companyId, ApplicationStatusRequest request);

    boolean hasApplied(String seekerId, String listingId);
}
