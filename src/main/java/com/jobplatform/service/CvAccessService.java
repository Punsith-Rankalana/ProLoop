package com.jobplatform.service;

import org.springframework.core.io.Resource;

public interface CvAccessService {

    record CvDownload(Resource resource, String filename, String contentType) {
    }

    /** The signed-in seeker's own current CV. */
    CvDownload ownCv(String seekerId);

    /** One of the seeker's own CV versions (uploads only). */
    CvDownload ownVersion(String seekerId, String versionId);

    /** The CV submitted with an application, only for the company that owns the vacancy. */
    CvDownload applicationCv(String applicationId, String companyId);
}
