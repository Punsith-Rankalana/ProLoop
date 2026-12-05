package com.jobplatform.controller;

import com.jobplatform.cv.CvVersionService;
import com.jobplatform.dto.response.CvVersionResponse;
import com.jobplatform.model.CvVersion;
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
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/** The seeker's own CV versions. A version is never edited: a change creates the next one. */
@RestController
@RequestMapping("/api/cv/versions")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('STUDENT', 'FREELANCER')")
public class CvVersionController {

    private final CvVersionService cvVersionService;
    private final CvAccessService cvAccessService;

    @GetMapping
    public ResponseEntity<List<CvVersionResponse>> list(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(cvVersionService.list(principal.getId()).stream()
                .map(v -> cvVersionService.describe(v, false)).toList());
    }

    @GetMapping("/{id}")
    public ResponseEntity<CvVersionResponse> one(@AuthenticationPrincipal UserPrincipal principal, @PathVariable String id) {
        return ResponseEntity.ok(cvVersionService.describe(cvVersionService.requireOwn(principal.getId(), id), true));
    }

    /** Saves a snapshot of the profile's skills, work history, projects and coursework as a new CV version. */
    @PostMapping("/builder")
    public ResponseEntity<CvVersionResponse> fromProfile(@AuthenticationPrincipal UserPrincipal principal,
                                                         @RequestBody(required = false) Map<String, String> body) {
        String label = body == null ? null : body.get("label");
        String summary = body == null ? null : body.get("summary");
        CvVersion v = cvVersionService.createFromProfile(principal.getId(), label, summary);
        return ResponseEntity.ok(cvVersionService.describe(v, true));
    }

    /** Uploads a PDF or DOCX as a new CV version. The same file again returns the existing version. */
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CvVersionResponse> upload(@AuthenticationPrincipal UserPrincipal principal,
                                                    @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(cvVersionService.describe(cvVersionService.addUpload(principal.getId(), file), false));
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> download(@AuthenticationPrincipal UserPrincipal principal, @PathVariable String id) {
        CvAccessService.CvDownload cv = cvAccessService.ownVersion(principal.getId(), id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(cv.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(cv.filename(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore())
                .body(cv.resource());
    }
}
