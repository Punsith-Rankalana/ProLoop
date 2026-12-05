package com.jobplatform.controller;

import com.jobplatform.dto.request.CompanyProfileRequest;
import com.jobplatform.dto.request.SeekerProfileRequest;
import com.jobplatform.model.Role;
import com.jobplatform.security.UserPrincipal;
import com.jobplatform.cv.CvVersionService;
import com.jobplatform.model.CvVersion;
import com.jobplatform.service.FileStorageService;
import com.jobplatform.storage.CvFileRules;
import com.jobplatform.service.ProfileServiceRegistry;
import com.jobplatform.service.impl.CompanyProfileServiceImpl;
import com.jobplatform.service.impl.SeekerProfileServiceImpl;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/profile")
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileServiceRegistry profileServiceRegistry;
    private final SeekerProfileServiceImpl seekerProfileService;
    private final CompanyProfileServiceImpl companyProfileService;
    private final FileStorageService fileStorageService;
    private final CvVersionService cvVersionService;

    @GetMapping("/me")
    public ResponseEntity<Object> getMyProfile(@AuthenticationPrincipal UserPrincipal principal) {
        Role role = Role.valueOf(principal.getRole());
        if (role == Role.ADMIN) {
            return ResponseEntity.ok(java.util.Map.of("role", "ADMIN", "message", "Admins do not have a user profile."));
        }
        Object profile = profileServiceRegistry.getProfile(role, principal.getId());
        return ResponseEntity.ok(profile);
    }

    @PutMapping("/seeker")
    @PreAuthorize("hasAnyRole('STUDENT', 'FREELANCER')")
    public ResponseEntity<Object> updateSeekerProfile(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody SeekerProfileRequest request) {
        return ResponseEntity.ok(seekerProfileService.createOrUpdateProfile(principal.getId(), request));
    }

    @PutMapping("/company")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<Object> updateCompanyProfile(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CompanyProfileRequest request) {
        return ResponseEntity.ok(companyProfileService.createOrUpdateProfile(principal.getId(), request));
    }

    @PostMapping("/seeker/cv")
    @PreAuthorize("hasAnyRole('STUDENT', 'FREELANCER')")
    public ResponseEntity<Object> uploadCv(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam("file") MultipartFile file) {
        seekerProfileService.getProfile(principal.getId()); // 404 before anything is written
        // Every upload becomes an immutable CV version (the same file again reuses the existing one).
        CvVersion version = cvVersionService.addUpload(principal.getId(), file);
        return ResponseEntity.ok(seekerProfileService.attachCv(principal.getId(), version.getFileKey(), version.getOriginalName()));
    }
}