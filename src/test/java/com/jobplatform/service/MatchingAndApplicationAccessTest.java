package com.jobplatform.service;

import com.jobplatform.ai.MatchScorer;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MatchingAndApplicationAccessTest {

    @Mock ApplicationRepository applications;
    @Mock ListingRepository listings;
    @Mock SeekerProfileRepository profiles;
    @Mock UserRepository users;
    @Mock NotificationService notifications;
    @Mock MatchScorer scorer;

    private Listing listing() {
        return Listing.builder().id("L1").companyId("c1").status(ListingStatus.OPEN).title("QA").build();
    }

    @Test
    void matchesForAnotherCompanysListingIsNotFoundAndScansNothing() {
        MatchingServiceImpl matching = new MatchingServiceImpl(listings, applications, profiles, users);
        when(listings.findById("L1")).thenReturn(Optional.of(listing()));

        assertThrows(ResourceNotFoundException.class, () -> matching.findMatches("L1", "other-company", 0, 20));
        verifyNoInteractions(applications, profiles, users);
    }

    @Test
    void matchesOnlyReadApplicantsOfThatListingAndNeverScanAllSeekers() {
        MatchingServiceImpl matching = new MatchingServiceImpl(listings, applications, profiles, users);
        when(listings.findById("L1")).thenReturn(Optional.of(listing()));
        Application a = Application.builder().id("a1").listingId("L1").seekerId("s1").matchScore(80).build();
        when(applications.findByListingIdAndStatusNot(eq("L1"), eq(ApplicationStatus.REJECTED), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(a)));
        when(profiles.findByUserIdIn(any())).thenReturn(List.of(SeekerProfile.builder().userId("s1").build()));
        when(users.findAllById(any())).thenReturn(List.of(User.builder().id("s1").name("Sam").build()));

        PageResponse<?> page = matching.findMatches("L1", "c1", 0, 1000);

        assertEquals(1, page.getItems().size());
        verify(profiles, never()).findAll();
        ArgumentCaptor<Pageable> p = ArgumentCaptor.forClass(Pageable.class);
        verify(applications).findByListingIdAndStatusNot(eq("L1"), eq(ApplicationStatus.REJECTED), p.capture());
        assertEquals(50, p.getValue().getPageSize(), "page size must be capped");
        assertNotNull(p.getValue().getSort().getOrderFor("id"), "id must be the final tie-breaker for stable pages");
    }

    @Test
    void applicantListUsesTargetedProfileLookupAndStableOrder() {
        ApplicationServiceImpl service = new ApplicationServiceImpl(
                applications, listings, profiles, users, notifications, scorer);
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
                applications, listings, profiles, users, notifications, scorer);
        when(listings.findById("L1")).thenReturn(Optional.of(listing()));
        assertThrows(ResourceNotFoundException.class, () -> service.getListingApplications("L1", "c2", 0, 20));
        verifyNoInteractions(applications, profiles);
    }

    @Test
    void applyingSnapshotsTheCvAndLaterProfileChangesDoNotAlterIt() {
        ApplicationServiceImpl service = new ApplicationServiceImpl(
                applications, listings, profiles, users, notifications, scorer);
        when(listings.findById("L1")).thenReturn(Optional.of(listing()));
        when(applications.existsByListingIdAndSeekerId("L1", "s1")).thenReturn(false);
        SeekerProfile profile = SeekerProfile.builder().userId("s1").cvFileKey("cv/v1.pdf").cvOriginalName("v1.pdf").build();
        when(profiles.findByUserId("s1")).thenReturn(Optional.of(profile));
        when(scorer.score(any(), any())).thenReturn(new MatchScorer.MatchResult(50, 0, 0, 0, List.of(), List.of()));
        when(users.findById("s1")).thenReturn(Optional.of(User.builder().id("s1").name("Sam").build()));
        when(applications.save(any(Application.class))).thenAnswer(i -> i.getArgument(0));

        service.apply("s1", new com.jobplatform.dto.request.ApplicationRequest() {{ setListingId("L1"); }});

        profile.setCvFileKey("cv/v2.pdf"); // seeker uploads a new CV afterwards
        ArgumentCaptor<Application> saved = ArgumentCaptor.forClass(Application.class);
        verify(applications).save(saved.capture());
        assertEquals("cv/v1.pdf", saved.getValue().getCvFileKey());
    }
}
