package com.jobplatform.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobplatform.cv.AnalysisBuilder;
import com.jobplatform.cv.ApplicationAnalysisService;
import com.jobplatform.cv.CvVersionService;
import com.jobplatform.dto.response.ApplicationResponse;
import com.jobplatform.dto.response.EvidenceResponse;
import com.jobplatform.dto.response.MatchedCandidateResponse;
import com.jobplatform.dto.response.PageResponse;
import com.jobplatform.dto.response.RankedApplicantsPage;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.matching.MatchingProperties;
import com.jobplatform.model.*;
import com.jobplatform.repository.*;
import com.jobplatform.service.impl.ApplicationServiceImpl;
import com.jobplatform.service.impl.MatchingServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.UpdateDefinition;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** The recruiter ranking: only current scores are ranked; stale, pending and legacy ones are shown apart and labelled. */
@ExtendWith(MockitoExtension.class)
class RankedApplicantsTest {

    static final int V = AnalysisBuilder.SCORING_VERSION;

    @Mock ApplicationRepository applications;
    @Mock ListingRepository listings;
    @Mock SeekerProfileRepository profiles;
    @Mock UserRepository users;
    @Mock NotificationService notifications;
    @Mock CvVersionService cvVersions;
    @Mock ApplicationAnalysisService analysisService;
    @Mock CvVersionRepository versions;
    @Mock CvExtractionRepository extractions;
    @Mock ApplicationAnalysisRepository analyses;
    @Mock MongoTemplate mongo;
    MatchingServiceImpl matching;

    @BeforeEach
    void setUp() {
        matching = new MatchingServiceImpl(listings, applications, profiles, users);
        lenient().when(profiles.findByUserIdIn(any())).thenReturn(List.of());
        lenient().when(users.findAllById(any())).thenAnswer(i -> {
            List<User> out = new java.util.ArrayList<>();
            for (Object id : (Iterable<?>) i.getArgument(0)) out.add(User.builder().id(id.toString()).name("Name " + id).build());
            return out;
        });
    }

    private Listing listing(int criteria) {
        return Listing.builder().id("L1").companyId("c1").title("QA").status(ListingStatus.OPEN).criteriaVersion(criteria).build();
    }

    private Application app(String id, String status, int criteria, int scoring, int score) {
        return Application.builder().id(id).listingId("L1").seekerId("s-" + id).status(ApplicationStatus.PENDING).statusRank(1)
                .scoreStatus(status).scoreCriteriaVersion(criteria).scoreScoringVersion(scoring).matchScore(score).build();
    }

    // ── what counts towards the ranking ──────────────────────────────────────

    @Test
    void theRankingAsksForExactlyTheCurrentCriteriaAndScoringVersions() {
        when(listings.findById("L1")).thenReturn(Optional.of(listing(3)));
        when(applications.findRanked(eq("L1"), anyInt(), anyInt(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        when(applications.countNotRanked(any(), anyInt(), anyInt())).thenReturn(0L);

        RankedApplicantsPage page = matching.findMatches("L1", "c1", "ranked", 0, 20);

        verify(applications).findRanked(eq("L1"), eq(3), eq(V), any(Pageable.class));
        assertEquals(3, page.listingCriteriaVersion());
        assertEquals(V, page.scoringVersion());
    }

    @Test
    void rankedApplicantsGetRankNumbersContinuingAcrossPagesAndOrderedByScoreThenTimeThenId() {
        when(listings.findById("L1")).thenReturn(Optional.of(listing(1)));
        when(applications.findRanked(eq("L1"), eq(1), eq(V), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(app("a3", "CURRENT", 1, V, 70), app("a4", "NEEDS_REVIEW", 1, V, 65)), PageRequest.of(1, 2), 5));
        when(applications.countNotRanked(any(), anyInt(), anyInt())).thenReturn(2L);

        RankedApplicantsPage page = matching.findMatches("L1", "c1", "ranked", 1, 2);

        assertEquals(List.of(3, 4), page.items().stream().map(MatchedCandidateResponse::getRank).toList());
        assertEquals(70, page.items().get(0).getMatchScore());
        assertEquals("NEEDS_REVIEW", page.items().get(1).getScoreStatus(), "thin evidence stays labelled even inside the ranking");
        assertEquals(5, page.rankedTotal());
        assertEquals(2, page.unrankedTotal());
        ArgumentCaptor<Pageable> p = ArgumentCaptor.forClass(Pageable.class);
        verify(applications).findRanked(any(), anyInt(), anyInt(), p.capture());
        assertNotNull(p.getValue().getSort().getOrderFor("matchScore"));
        assertNotNull(p.getValue().getSort().getOrderFor("appliedAt"));
        assertNotNull(p.getValue().getSort().getOrderFor("id"));
    }

    @Test
    void pendingRecalculatingAndLegacyApplicantsAreShownOutsideTheRankingWithoutARankOrCurrentPercentage() {
        when(listings.findById("L1")).thenReturn(Optional.of(listing(2)));
        Application waiting = app("a1", "PENDING_CV", 2, 0, 0);
        Application stale = app("a2", "CURRENT", 1, V, 88);          // calculated for criteria version 1, the vacancy is now at 2
        Application legacy = app("a3", "LEGACY", 0, 0, 72);          // old profile-based score
        when(applications.findNotRanked(eq("L1"), eq(2), eq(V), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(waiting, stale, legacy)));
        when(applications.countRanked(any(), anyInt(), anyInt())).thenReturn(0L);

        RankedApplicantsPage page = matching.findMatches("L1", "c1", "unranked", 0, 20);

        assertEquals("unranked", page.group());
        for (MatchedCandidateResponse r : page.items()) {
            assertNull(r.getRank(), r.getApplicationId());
            assertFalse(r.isRanked());
            assertNull(r.getMatchScore(), "no current percentage outside the ranking: " + r.getApplicationId());
            assertNotNull(r.getStatus(), "review and shortlisting stay available");
        }
        assertEquals("PENDING_CV", page.items().get(0).getScoreStatus());
        assertEquals("PENDING_REFRESH", page.items().get(1).getScoreStatus(), "the stored CURRENT is not trusted for old criteria");
        assertEquals("LEGACY", page.items().get(2).getScoreStatus());
        assertEquals(72, page.items().get(2).getOlderScore(), "the older figure is kept but only as an older, labelled one");
        assertNull(page.items().get(1).getOlderScore());
    }

    @Test
    void anotherCompanyStillGetsNothing() {
        when(listings.findById("L1")).thenReturn(Optional.of(listing(1)));
        assertThrows(ResourceNotFoundException.class, () -> matching.findMatches("L1", "someone-else", "ranked", 0, 20));
        assertThrows(ResourceNotFoundException.class, () -> matching.findMatches("L1", "someone-else", "unranked", 0, 20));
        verifyNoInteractions(applications);
    }

    // ── a vacancy edit ───────────────────────────────────────────────────────

    @Test
    void afterAVacancyEditTheApplicantListShowsTheOldScoreAsPendingNotAsCurrent() {
        ApplicationServiceImpl service = new ApplicationServiceImpl(applications, listings, profiles, users, notifications, cvVersions, analysisService);
        when(listings.findById("L1")).thenReturn(Optional.of(listing(2)));      // edited: version 1 -> 2
        Application old = app("a1", "CURRENT", 1, V, 91);
        when(applications.findByListingId(eq("L1"), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(old)));

        PageResponse<ApplicationResponse> page = service.getListingApplications("L1", "c1", 0, 20);

        ApplicationResponse r = page.getItems().get(0);
        assertEquals("PENDING_REFRESH", r.getScoreStatus());
        assertNull(r.getCurrentMatchScore());
        assertNull(r.getOlderScore());
    }

    @Test
    void aCurrentScoreForTheCurrentCriteriaIsShownAsCurrent() {
        ApplicationServiceImpl service = new ApplicationServiceImpl(applications, listings, profiles, users, notifications, cvVersions, analysisService);
        when(listings.findById("L1")).thenReturn(Optional.of(listing(2)));
        when(applications.findByListingId(eq("L1"), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(app("a1", "CURRENT", 2, V, 91))));
        ApplicationResponse r = service.getListingApplications("L1", "c1", 0, 20).getItems().get(0);
        assertEquals("CURRENT", r.getScoreStatus());
        assertEquals(91, r.getCurrentMatchScore());
    }

    // ── a stale analysis job finishing late ──────────────────────────────────

    private ApplicationAnalysisService realAnalysis() {
        return new ApplicationAnalysisService(applications, listings, versions, extractions, analyses, new MatchingProperties(), mongo,
                new ObjectMapper(), Runnable::run);
    }

    private void cvIsReady() {
        when(versions.findById("cv1")).thenReturn(Optional.of(CvVersion.builder().id("cv1").seekerId("s1").version(1).source(CvVersion.BUILDER).build()));
        when(extractions.findByCvVersionId("cv1")).thenReturn(Optional.of(CvExtraction.builder().cvVersionId("cv1").status(CvExtraction.READY)
                .readable(true).enriched(true).content(CvContent.builder().skills(List.of("Postman")).experience(List.of()).projects(List.of())
                        .coursework(List.of()).build()).build()));
        when(analyses.findByApplicationIdAndCvVersionIdAndCriteriaVersionAndScoringVersion(any(), any(), anyInt(), anyInt())).thenReturn(Optional.empty());
        when(analyses.save(any(ApplicationAnalysis.class))).thenAnswer(i -> i.getArgument(0));
    }

    private Listing qaListing(int criteria) {
        return Listing.builder().id("L1").companyId("c1").title("QA").sector(Sector.INTERNSHIP).status(ListingStatus.OPEN)
                .requiredSkills(List.of("Postman")).requiredSkillIds(List.of("postman")).roleFamilyIds(List.of("qa-testing")).criteriaVersion(criteria).build();
    }

    @Test
    void aJobThatFinishesAfterTheVacancyWasEditedRecordsPendingNotCurrentAndNeverMovesAScoreBackwards() {
        ApplicationAnalysisService svc = realAnalysis();
        // the job starts when the vacancy is at version 1; by the time it writes, the vacancy is at version 2
        when(listings.findById("L1")).thenReturn(Optional.of(qaListing(1)), Optional.of(qaListing(2)));
        cvIsReady();
        Application a = Application.builder().id("a1").listingId("L1").seekerId("s1").cvVersionId("cv1").build();

        svc.analyse(a);

        ArgumentCaptor<Query> q = ArgumentCaptor.forClass(Query.class);
        ArgumentCaptor<UpdateDefinition> u = ArgumentCaptor.forClass(UpdateDefinition.class);
        verify(mongo).updateFirst(q.capture(), u.capture(), eq(Application.class));
        String update = u.getValue().getUpdateObject().toString();
        assertTrue(update.contains("scoreStatus=PENDING_REFRESH"), "an old calculation is never marked current: " + update);
        assertFalse(update.contains("scoreStatus=CURRENT"));
        assertTrue(update.contains("scoreCriteriaVersion=1"), "it says which version it was calculated for");
        String where = q.getValue().getQueryObject().toString();
        assertTrue(where.contains("scoreCriteriaVersion") && where.contains("$lte"),
                "the write only applies while the stored score is not for a newer version: " + where);
    }

    @Test
    void aJobForTheCurrentVersionIsStampedCurrentWithTheScoringVersion() {
        ApplicationAnalysisService svc = realAnalysis();
        when(listings.findById("L1")).thenReturn(Optional.of(qaListing(2)));
        cvIsReady();
        svc.analyse(Application.builder().id("a1").listingId("L1").seekerId("s1").cvVersionId("cv1").build());
        ArgumentCaptor<UpdateDefinition> u = ArgumentCaptor.forClass(UpdateDefinition.class);
        verify(mongo).updateFirst(any(Query.class), u.capture(), eq(Application.class));
        String update = u.getValue().getUpdateObject().toString();
        assertTrue(update.contains("scoreCriteriaVersion=2") && update.contains("scoreScoringVersion=" + V), update);
        assertTrue(update.contains("scoreStatus=CURRENT") || update.contains("scoreStatus=NEEDS_REVIEW"));
    }

    // ── an older application with only a legacy score ────────────────────────

    @Test
    void anOlderApplicationWithOnlyALegacyScoreHasNoCurrentPercentageAndSaysNoCvIsOnRecord() {
        ApplicationAnalysisService svc = realAnalysis();
        Application legacy = Application.builder().id("a1").listingId("L1").seekerId("s1").matchScore(72).build(); // no cvVersionId, no CV
        when(applications.findById("a1")).thenReturn(Optional.of(legacy));
        when(listings.findById("L1")).thenReturn(Optional.of(qaListing(1)));

        EvidenceResponse e = svc.evidenceFor("a1", "c1");

        assertEquals("LEGACY", e.scoreStatus());
        assertNull(e.percent(), "no current match percentage");
        assertTrue(e.message().contains("No submitted CV on record"));
        verifyNoInteractions(analyses);
    }
}
