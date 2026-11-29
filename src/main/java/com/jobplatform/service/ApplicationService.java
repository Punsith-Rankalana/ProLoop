package com.jobplatform.service;

import com.jobplatform.dto.request.ApplicationRequest;
import com.jobplatform.dto.request.ApplicationStatusRequest;
import com.jobplatform.dto.response.ApplicationResponse;

import java.util.List;

public interface ApplicationService {

    ApplicationResponse apply(String seekerId, ApplicationRequest request);

    List<ApplicationResponse> getMyApplications(String seekerId);

    List<ApplicationResponse> getListingApplications(String listingId, String companyId);

    ApplicationResponse updateStatus(String applicationId, String companyId, ApplicationStatusRequest request);

    boolean hasApplied(String seekerId, String listingId);
}
