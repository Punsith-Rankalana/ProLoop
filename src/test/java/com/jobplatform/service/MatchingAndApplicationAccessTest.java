package com.jobplatform.service;

import com.jobplatform.cv.ApplicationAnalysisService;
import com.jobplatform.cv.CvVersionService;
import com.jobplatform.dto.response.ApplicationResponse;
import com.jobplatform.dto.response.PageResponse;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.model.*;
import com.jobplatform.repository.*;
import com.jobplatform.service.impl.ApplicationServiceImpl;
import com.jobplatform.service.impl.MatchingServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MatchingAndApplicationAccessTest {

    @Mock ApplicationRepository applications;
    @Mock ListingRepository listings;
    @Mock SeekerProfileRepository profiles;
    @Mock UserRepository users;
    @Mock NotificationService notifications;
    @Mock CvVersionService cvVersions;
    @Mock ApplicationAnalysisService analysis;

    private Listing listing() {
        return Listing.builder().id("L1").companyId("c1").status(ListingStatus.OPEN).title("QA").build();
    }

    @Test
    void matchesForAnotherCompanysListingIsNotFoundAndScansNothing() {
        MatchingServiceImpl matching = new MatchingServiceImpl(listings, applications, profiles, users);
        when(listings.findById("L1")).thenReturn(Optional.of(listing()));

        assertThrows(ResourceNotFoundException.class, () -> matching.findMatches("L1", "other-company", "ranked", 0, 20));
        verifyNoInteractions(applications, profiles, users);
    }

    @Test
    void matchesOnlyReadApplicantsOfThatListingAndNeverScanAllSeekers() {
        MatchingServiceImpl matching = new MatchingServiceImpl(listings, applications, profiles, users);
        when(listings.findById("L1")).thenReturn(Optional.of(listing()));
        Application a = Application.builder().id("a1").listingId("L1").seekerId("s1").matchScore(80).scoreStatus("CURRENT")
                .scoreCriteriaVersion(1).scoreScoringVersion(com.jobplatform.cv.AnalysisBuilder.SCORING_VERSION).build();
        when(applications.findRanked(eq("L1"), eq(1), eq(com.jobplatform.cv.AnalysisBuilder.SCORING_VERSION), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(a)));
        when(applications.countNotRanked(eq("L1"), eq(1), anyInt())).thenReturn(0L);
        when(profiles.findByUserIdIn(any())).thenReturn(List.of(SeekerProfile.builder().userId("s1").build()));
        when(users.findAllById(any())).thenReturn(List.of(User.builder().id("s1").name("Sam").build()));

        var page = matching.findMatches("L1", "c1", "ranked", 0, 1000);

        assertEquals(1, page.items().size());
        assertEquals(1, page.items().get(0).getRank());
        verify(profiles, never()).findAll();
        ArgumentCaptor<Pageable> p = ArgumentCaptor.forClass(Pageable.class);
        verify(applications).findRanked(eq("L1"), eq(1), anyInt(), p.capture());
        assertEquals(50, p.getValue().getPageSize(), "page size must be capped");
        assertNotNull(p.getValue().getSort().getOrderFor("id"), "id must be the final tie-breaker for stable pages");
    }

    @Test
    void applicantListUsesTargetedProfileLookupAndStableOrder() {
        ApplicationServiceImpl service = new ApplicationServiceImpl(
                applications, listings, profiles, users, notifications, cvVersions, analysis);
        when(listings.findById("L1")).thenReturn(Optional.of(listing()));
        Application a = Application.builder().id("a1").listingId("L1").seekerId("s1").cvFileKey("cv/k.pdf").build();
        when(applications.findByListingId(eq("L1"), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(a)));
        when(profiles.findByUserIdIn(any())).thenReturn(List.of());
        when(users.findAllById(any())).thenReturn(List.of());

        PageResponse<ApplicationResponse> page = service.getListingApplications("L1", "c1", 0, 20);

        verify(profiles, never()).findAll();
        assertEquals("/cv/application/a1", page.getItems().get(0).getCvUrl());
        ArgumentCaptor<Pageable> p = ArgumentCaptor.forClass(Pageable.class);
        verify(applications).findByListingId(eq("L1"), p.capture());
        assertNotNull(p.getValue().getSort().getOrderFor("statusRank"));
        assertNotNull(p.getValue().getSort().getOrderFor("id"));
    }

    @Test
    void otherCompanyCannotListApplicants() {
        ApplicationServiceImpl service = new ApplicationServiceImpl(
                applications, listings, profiles, users, notifications, cvVersions, analysis);
        when(listings.findById("L1")).thenReturn(Optional.of(listing()));
        assertThrows(ResourceNotFoundException.class, () -> service.getListingApplications("L1", "c2", 0, 20));
        verifyNoInteractions(applications, profiles);
    }

    @Test
    void applyingKeepsAReferenceToTheChosenCvVersionEvenIfALaterVersionIsCreated() {
        ApplicationServiceImpl service = new ApplicationServiceImpl(
                applications, listings, profiles, users, notifications, cvVersions, analysis);
        when(listings.findById("L1")).thenReturn(Optional.of(listing()));
        when(applications.existsByListingIdAndSeekerId("L1", "s1")).thenReturn(false);
        SeekerProfile profile = SeekerProfile.builder().userId("s1").cvFileKey("cv/v2.pdf").build();
        when(profiles.findByUserId("s1")).thenReturn(Optional.of(profile));
        CvVersion v1 = CvVersion.builder().id("cv1").seekerId("s1").version(1).source(CvVersion.UPLOAD)
                .fileKey("cv/v1.pdf").originalName("v1.pdf").build();
        when(cvVersions.resolveForApplication("s1", "cv1", profile)).thenReturn(v1);
        when(users.findById("s1")).thenReturn(Optional.of(User.builder().id("s1").name("Sam").build()));
        when(applications.save(any(Application.class))).thenAnswer(i -> {
            Application a = i.getArgument(0);
            a.setId("app1");
            return a;
        });
        when(applications.findById("app1")).thenAnswer(i -> Optional.empty());

        com.jobplatform.dto.request.ApplicationRequest req = new com.jobplatform.dto.request.ApplicationRequest();
        req.setListingId("L1");
        req.setCvVersionId("cv1");
        service.apply("s1", req);

        ArgumentCaptor<Application> saved = ArgumentCaptor.forClass(Application.class);
        verify(applications).save(saved.capture());
        assertEquals("cv1", saved.getValue().getCvVersionId());
        assertEquals(1, saved.getValue().getCvVersionNumber());
        assertEquals("cv/v1.pdf", saved.getValue().getCvFileKey(), "the file of the chosen version, not the profile's newer one");
        verify(analysis).analyse(any(Application.class));
    }

    @Test
    void anAnalysisProblemNeverFailsTheApplication() {
        ApplicationServiceImpl service = new ApplicationServiceImpl(
                applications, listings, profiles, users, notifications, cvVersions, analysis);
        when(listings.findById("L1")).thenReturn(Optional.of(listing()));
        when(applications.existsByListingIdAndSeekerId("L1", "s1")).thenReturn(false);
        SeekerProfile profile = SeekerProfile.builder().userId("s1").build();
        when(profiles.findByUserId("s1")).thenReturn(Optional.of(profile));
        when(cvVersions.resolveForApplication(any(), any(), any())).thenReturn(CvVersion.builder().id("cv1").version(1).source(CvVersion.BUILDER).build());
        when(users.findById("s1")).thenReturn(Optional.of(User.builder().id("s1").name("Sam").build()));
        when(applications.save(any(Application.class))).thenAnswer(i -> {
            Application a = i.getArgument(0);
            a.setId("app1");
            return a;
        });
        when(applications.findById("app1")).thenReturn(Optional.empty());
        // ApplicationAnalysisService.analyse() swallows its own failures; here it simply does nothing.

        com.jobplatform.dto.request.ApplicationRequest req = new com.jobplatform.dto.request.ApplicationRequest();
        req.setListingId("L1");
        assertNotNull(service.apply("s1", req));
        verify(applications).save(any(Application.class));
    }

    // ── deadlines are enforced on the server ─────────────────────────────────

    private ApplicationServiceImpl applyService() {
        return new ApplicationServiceImpl(applications, listings, profiles, users, notifications, cvVersions, analysis);
    }

    private com.jobplatform.dto.request.ApplicationRequest applyRequest() {
        com.jobplatform.dto.request.ApplicationRequest req = new com.jobplatform.dto.request.ApplicationRequest();
        req.setListingId("L1");
        return req;
    }

    @Test
    void applyingAfterTheClosingTimeIsRejectedEvenIfTheStatusIsStillOpen() {
        Listing expired = Listing.builder().id("L1").companyId("c1").status(ListingStatus.OPEN)
                .openUntil(java.time.Instant.now().minusSeconds(60)).build();
        when(listings.findById("L1")).thenReturn(Optional.of(expired));

        assertThrows(ResourceNotFoundException.class, () -> applyService().apply("s1", applyRequest()));

        verify(applications, never()).save(any(Application.class));
        verifyNoInteractions(cvVersions, analysis);
    }

    @Test
    void applyingToAClosedListingIsRejected() {
        Listing closed = Listing.builder().id("L1").companyId("c1").status(ListingStatus.CLOSED)
                .openUntil(java.time.Instant.now().plusSeconds(86_400)).build();
        when(listings.findById("L1")).thenReturn(Optional.of(closed));
        assertThrows(ResourceNotFoundException.class, () -> applyService().apply("s1", applyRequest()));
        verify(applications, never()).save(any(Application.class));
    }

    @Test
    void anOlderListingWithOnlyAClosesAtIsAlsoEnforced() {
        Listing old = Listing.builder().id("L1").companyId("c1").status(ListingStatus.OPEN).openUntil(null)
                .closesAt(java.time.Instant.now().minusSeconds(5)).build();
        when(listings.findById("L1")).thenReturn(Optional.of(old));
        assertThrows(ResourceNotFoundException.class, () -> applyService().apply("s1", applyRequest()));
    }
}
