package com.jobplatform.service.impl;

import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.model.Application;
import com.jobplatform.model.Listing;
import com.jobplatform.model.SeekerProfile;
import com.jobplatform.repository.ApplicationRepository;
import com.jobplatform.repository.ListingRepository;
import com.jobplatform.repository.SeekerProfileRepository;
import com.jobplatform.service.CvAccessService;
import com.jobplatform.service.FileStorageService;
import com.jobplatform.storage.CvFileRules;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CvAccessServiceImpl implements CvAccessService {

    private static final String NOT_FOUND = "CV not found";

    private final SeekerProfileRepository seekerProfileRepository;
    private final ApplicationRepository applicationRepository;
    private final ListingRepository listingRepository;
    private final FileStorageService fileStorageService;
    private final com.jobplatform.repository.CvVersionRepository cvVersionRepository;

    @Override
    public CvDownload ownCv(String seekerId) {
        SeekerProfile profile = seekerProfileRepository.findByUserId(seekerId)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND));
        return download(profile.getCvFileKey(), profile.getCvOriginalName());
    }

    @Override
    public CvDownload ownVersion(String seekerId, String versionId) {
        com.jobplatform.model.CvVersion v = cvVersionRepository.findById(versionId)
                .filter(x -> seekerId.equals(x.getSeekerId()))
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND));
        return download(v.getFileKey(), v.getOriginalName());
    }

    @Override
    public CvDownload applicationCv(String applicationId, String companyId) {
        Application application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND));
        // Ownership comes from the listing, not from the denormalised companyId on the application.
        Listing listing = listingRepository.findById(application.getListingId())
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND));
        if (companyId == null || !companyId.equals(listing.getCompanyId())) {
            throw new ResourceNotFoundException(NOT_FOUND);
        }
        if (application.getCvFileKey() == null) {
            throw new ResourceNotFoundException("No submitted CV on record.");
        }
        return download(application.getCvFileKey(), application.getCvOriginalName());
    }

    private CvDownload download(String key, String originalName) {
        if (key == null || !CvFileRules.isValidKey(key)) {
            throw new ResourceNotFoundException(NOT_FOUND);
        }
        String filename = originalName != null ? originalName : "cv";
        return new CvDownload(fileStorageService.loadPrivate(key), filename, CvFileRules.contentTypeForKey(key));
    }
}
