package com.jobplatform.controller;

import com.jobplatform.security.UserPrincipal;
import com.jobplatform.service.CvAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/cv")
@RequiredArgsConstructor
public class CvController {

    private final CvAccessService cvAccessService;

    /** Seeker: download their own current CV. */
    @GetMapping("/me")
    @PreAuthorize("hasAnyRole('STUDENT', 'FREELANCER')")
    public ResponseEntity<Resource> myCv(@AuthenticationPrincipal UserPrincipal principal) {
        return respond(cvAccessService.ownCv(principal.getId()));
    }

    /** Company: the CV submitted with an application to one of their vacancies. */
    @GetMapping("/application/{applicationId}")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<Resource> applicationCv(
            @PathVariable String applicationId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return respond(cvAccessService.applicationCv(applicationId, principal.getId()));
    }

    private ResponseEntity<Resource> respond(CvAccessService.CvDownload cv) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(cv.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(cv.filename(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore())
                .body(cv.resource());
    }
}
