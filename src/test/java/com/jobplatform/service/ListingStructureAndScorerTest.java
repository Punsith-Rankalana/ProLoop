package com.jobplatform.service;

import com.jobplatform.ai.AiProperties;
import com.jobplatform.ai.MatchScorer;
import com.jobplatform.ai.SkillNormalizer;
import com.jobplatform.dto.request.ListingRequest;
import com.jobplatform.exception.InvalidRequestException;
import com.jobplatform.mapper.ListingMapper;
import com.jobplatform.model.*;
import com.jobplatform.repository.CompanyProfileRepository;
import com.jobplatform.repository.ExamRepository;
import com.jobplatform.repository.ListingRepository;
import com.jobplatform.service.impl.ListingServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ListingStructureAndScorerTest {

    @Mock ListingRepository listings;
    @Mock CompanyProfileRepository companies;
    @Mock ExamRepository exams;
    @Mock com.jobplatform.cv.ApplicationAnalysisService analysis;
    @Mock org.springframework.data.mongodb.core.MongoTemplate mongo;
    ListingServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ListingServiceImpl(listings, companies, exams, new ListingMapper(), analysis, mongo);
    }

    private ListingRequest request() {
        ListingRequest r = new ListingRequest();
        r.setTitle("QA Tester");
        r.setSector(Sector.INTERNSHIP);
        r.setRequiredSkills(List.of("JS", "Postman"));
        r.setPreferredSkills(List.of("javascript", "Selenium"));
        return r;
    }

    @Test
    void savingStoresSkillIdsRoleFamiliesAndExpiryWithoutAnyAiService() {
        when(companies.findByUserId("c1")).thenReturn(Optional.empty());
        service.createListing("c1", request());

        ArgumentCaptor<Listing> saved = ArgumentCaptor.forClass(Listing.class);
        verify(listings).save(saved.capture());
        Listing l = saved.getValue();
        assertEquals(List.of("javascript", "postman"), l.getRequiredSkillIds());
        assertEquals(List.of("selenium"), l.getPreferredSkillIds(), "a skill that is required is not also preferred");
        assertEquals(List.of("qa-testing"), l.getRoleFamilyIds());
        assertEquals("MANUAL", l.getStructureSource());
        assertNotNull(l.getInputFingerprint());
        assertTrue(l.getOpenUntil().isAfter(Instant.parse("3000-01-01T00:00:00Z")));
    }

    @Test
    void onSiteNeedsAnOfficeAndDeadlinesMustBeInTheFuture() {
        ListingRequest onSite = request();
        onSite.setWorkMode(WorkMode.ON_SITE);
        assertThrows(InvalidRequestException.class, () -> service.createListing("c1", onSite));

        ListingRequest past = request();
        past.setClosesAt(Instant.now().minusSeconds(60));
        assertThrows(InvalidRequestException.class, () -> service.createListing("c1", past));
        verify(listings, never()).save(any());
    }

    @Test
    void scorerUsesSkillIdIntersectionSoJsMatchesJavaScript() {
        MatchScorer scorer = new MatchScorer(new SkillNormalizer(), new AiProperties());
        Listing listing = Listing.builder().title("QA").requiredSkills(List.of("JavaScript", "Postman"))
                .requiredSkillIds(List.of("javascript", "postman")).build();
        SeekerProfile seeker = SeekerProfile.builder().skills(List.of("JS")).skillIds(List.of("javascript")).build();

        MatchScorer.MatchResult r = scorer.score(seeker, listing);

        assertEquals(List.of("JavaScript"), r.matchedSkills());
        assertEquals(List.of("Postman"), r.missingSkills());
    }

    @Test
    void javaDoesNotMatchJavaScript() {
        MatchScorer scorer = new MatchScorer(new SkillNormalizer(), new AiProperties());
        Listing listing = Listing.builder().requiredSkills(List.of("JavaScript")).build();
        SeekerProfile seeker = SeekerProfile.builder().skills(List.of("Java")).build();
        assertEquals(0, scorer.score(seeker, listing).score(), "no overlap and no semantic score means excluded");
    }

    // ── editing criteria ─────────────────────────────────────────────────────

    private Listing existing() {
        when(companies.findByUserId("c1")).thenReturn(Optional.empty());
        service.createListing("c1", request());
        ArgumentCaptor<Listing> saved = ArgumentCaptor.forClass(Listing.class);
        verify(listings).save(saved.capture());
        Listing created = saved.getValue();
        created.setId("L1");
        created.setCompanyId("c1");
        created.setStatus(ListingStatus.OPEN);
        clearInvocations(listings);
        when(listings.findById("L1")).thenReturn(Optional.of(created));
        return created;
    }

    @Test
    void changingTheCriteriaBumpsTheVersionAndQueuesARefreshForEveryApplicant() {
        Listing l = existing();
        ListingRequest edit = request();
        edit.setRequiredSkills(List.of("JS", "Postman", "Jira")); // a new required skill

        service.updateListing("c1", "L1", edit);

        assertEquals(2, l.getCriteriaVersion());
        assertEquals(List.of("javascript", "postman", "jira"), l.getRequiredSkillIds());
        verify(analysis).refreshForListing("L1");
    }

    @Test
    void savingTheSameCriteriaAgainChangesNothingAndRecalculatesNothing() {
        Listing l = existing();
        service.updateListing("c1", "L1", request());
        assertEquals(1, l.getCriteriaVersion());
        verify(analysis, never()).refreshForListing(any());
    }

    @Test
    void onlyTheOwnerCanEditAndOnlyWhileOpen() {
        Listing l = existing();
        assertThrows(com.jobplatform.exception.ResourceNotFoundException.class, () -> service.updateListing("other", "L1", request()));
        l.setStatus(ListingStatus.CLOSED);
        assertThrows(InvalidRequestException.class, () -> service.updateListing("c1", "L1", request()));
        verify(analysis, never()).refreshForListing(any());
    }
}
