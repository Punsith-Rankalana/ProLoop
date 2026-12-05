package com.jobplatform.cv;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobplatform.dto.response.EvidenceResponse;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.matching.MatchingProperties;
import com.jobplatform.model.*;
import com.jobplatform.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.data.mongodb.core.query.UpdateDefinition;

import java.lang.reflect.Field;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ApplicationAnalysisServiceTest {

    @Mock ApplicationRepository applications;
    @Mock ListingRepository listings;
    @Mock CvVersionRepository versions;
    @Mock CvExtractionRepository extractions;
    @Mock ApplicationAnalysisRepository analyses;
    @Mock MongoTemplate mongo;
    ApplicationAnalysisService service;
    final AtomicInteger direct = new AtomicInteger();

    @BeforeEach
    void setUp() {
        service = new ApplicationAnalysisService(applications, listings, versions, extractions, analyses, new MatchingProperties(),
                mongo, new ObjectMapper(), r -> {
            direct.incrementAndGet();
            r.run();
        });
    }

    private Listing listing(int criteria) {
        return Listing.builder().id("L1").companyId("c1").title("QA Engineer").sector(Sector.INTERNSHIP).status(ListingStatus.OPEN)
                .requiredSkills(List.of("Postman", "Jira")).requiredSkillIds(List.of("postman", "jira"))
                .roleFamilyIds(List.of("qa-testing")).criteriaVersion(criteria).build();
    }

    private Application app() {
        return Application.builder().id("a1").listingId("L1").seekerId("s1").cvVersionId("cv1").cvVersionNumber(1).build();
    }

    private void readableCv() {
        when(versions.findById("cv1")).thenReturn(Optional.of(CvVersion.builder().id("cv1").seekerId("s1").version(1).source(CvVersion.BUILDER).build()));
        when(extractions.findByCvVersionId("cv1")).thenReturn(Optional.of(CvExtraction.builder().cvVersionId("cv1").status(CvExtraction.READY)
                .readable(true).enriched(true).content(CvContent.builder().skills(List.of("Postman")).experience(List.of()).projects(List.of())
                        .coursework(List.of()).build()).build()));
    }

    private String lastUpdate() {
        ArgumentCaptor<UpdateDefinition> u = ArgumentCaptor.forClass(UpdateDefinition.class);
        verify(mongo, atLeastOnce()).updateFirst(any(Query.class), u.capture(), eq(Application.class));
        return u.getValue().getUpdateObject().toString();
    }

    @Test
    void whileTheCvIsStillBeingReadTheApplicationIsMarkedPendingAndNothingIsScored() {
        when(listings.findById("L1")).thenReturn(Optional.of(listing(1)));
        when(versions.findById("cv1")).thenReturn(Optional.of(CvVersion.builder().id("cv1").build()));
        when(extractions.findByCvVersionId("cv1")).thenReturn(Optional.of(CvExtraction.builder().status(CvExtraction.PENDING).build()));

        service.analyse(app());

        assertTrue(lastUpdate().contains("scoreStatus=PENDING_CV"));
        verify(analyses, never()).save(any());
    }

    @Test
    void aFinishedReadingIsScoredOnceAndRepeatedRequestsReuseTheSavedResult() {
        when(listings.findById("L1")).thenReturn(Optional.of(listing(1)));
        readableCv();
        when(analyses.findByApplicationIdAndCvVersionIdAndCriteriaVersionAndScoringVersion("a1", "cv1", 1, AnalysisBuilder.SCORING_VERSION))
                .thenReturn(Optional.empty());
        when(analyses.save(any(ApplicationAnalysis.class))).thenAnswer(i -> i.getArgument(0));

        service.analyse(app());
        ArgumentCaptor<ApplicationAnalysis> saved = ArgumentCaptor.forClass(ApplicationAnalysis.class);
        verify(analyses, times(1)).save(saved.capture());
        assertTrue(lastUpdate().contains("scoreStatus=CURRENT"));

        // the same request again: the saved row is found, so nothing is calculated or stored a second time
        when(analyses.findByApplicationIdAndCvVersionIdAndCriteriaVersionAndScoringVersion("a1", "cv1", 1, AnalysisBuilder.SCORING_VERSION))
                .thenReturn(Optional.of(saved.getValue()));
        service.analyse(app());
        verify(analyses, times(1)).save(any());
    }

    @Test
    void whenCriteriaChangeTheNewVersionIsScoredSeparatelyAndTheOldResultIsKept() {
        when(listings.findById("L1")).thenReturn(Optional.of(listing(2)));
        readableCv();
        when(analyses.findByApplicationIdAndCvVersionIdAndCriteriaVersionAndScoringVersion(any(), any(), anyInt(), anyInt())).thenReturn(Optional.empty());
        when(analyses.save(any(ApplicationAnalysis.class))).thenAnswer(i -> i.getArgument(0));

        service.analyse(app());

        ArgumentCaptor<ApplicationAnalysis> saved = ArgumentCaptor.forClass(ApplicationAnalysis.class);
        verify(analyses).save(saved.capture());
        assertEquals(2, saved.getValue().getCriteriaVersion());
        verify(analyses, never()).delete(any());
        assertTrue(lastUpdate().contains("scoreCriteriaVersion=2"));
    }

    @Test
    void changedCriteriaMarkEveryScorePendingFirstThenRefreshInTheBackground() {
        when(listings.findById("L1")).thenReturn(Optional.of(listing(2)));
        when(applications.findByListingId(eq("L1"), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(app())));
        when(versions.findById("cv1")).thenReturn(Optional.of(CvVersion.builder().id("cv1").build()));
        when(extractions.findByCvVersionId("cv1")).thenReturn(Optional.of(CvExtraction.builder().status(CvExtraction.PENDING).build()));

        service.refreshForListing("L1");

        ArgumentCaptor<UpdateDefinition> marked = ArgumentCaptor.forClass(UpdateDefinition.class);
        verify(mongo).updateMulti(any(Query.class), marked.capture(), eq(Application.class));
        assertTrue(marked.getValue().getUpdateObject().toString().contains("scoreStatus=PENDING_REFRESH"));
        assertEquals(1, direct.get(), "the recalculation was handed to the background executor");
        verify(applications).findByListingId(eq("L1"), any(Pageable.class));
    }

    @Test
    void anAnalysisFailureNeverEscapes() {
        when(listings.findById("L1")).thenThrow(new IllegalStateException("db down"));
        assertDoesNotThrow(() -> service.analyse(app()));
    }

    // ── what the recruiter sees ──────────────────────────────────────────────

    @Test
    void anotherCompanyCannotSeeTheEvidence() {
        when(applications.findById("a1")).thenReturn(Optional.of(app()));
        when(listings.findById("L1")).thenReturn(Optional.of(listing(1)));
        assertThrows(ResourceNotFoundException.class, () -> service.evidenceFor("a1", "someone-else"));
        verifyNoInteractions(analyses);
    }

    @Test
    void evidenceShowsMatchedRequirementsWithExcerptsAndLabelsAnOldCriteriaScoreAsPending() {
        ApplicationAnalysisService svc = service;
        when(listings.findById("L1")).thenReturn(Optional.of(listing(1)));
        readableCv();
        when(analyses.findByApplicationIdAndCvVersionIdAndCriteriaVersionAndScoringVersion(any(), any(), anyInt(), anyInt())).thenReturn(Optional.empty());
        when(analyses.save(any(ApplicationAnalysis.class))).thenAnswer(i -> {
            ApplicationAnalysis a = i.getArgument(0);
            a.setComputedAt(Instant.now());
            return a;
        });
        svc.analyse(app());
        ArgumentCaptor<ApplicationAnalysis> saved = ArgumentCaptor.forClass(ApplicationAnalysis.class);
        verify(analyses).save(saved.capture());

        // 1) criteria unchanged: CURRENT, with the requirement table
        when(applications.findById("a1")).thenReturn(Optional.of(app()));
        when(analyses.findByApplicationIdAndCvVersionIdAndCriteriaVersionAndScoringVersion("a1", "cv1", 1, AnalysisBuilder.SCORING_VERSION))
                .thenReturn(Optional.of(saved.getValue()));
        EvidenceResponse now = svc.evidenceFor("a1", "c1");
        assertTrue(now.requirements().stream().anyMatch(r -> r.label().equals("Postman") && r.status().equals("SUPPORTED")));
        assertTrue(now.requirements().stream().anyMatch(r -> r.label().equals("Jira") && r.status().equals("NOT_SHOWN")));
        assertEquals(1, now.cvVersionNumber());

        // 2) the vacancy was edited (criteria version 2): the old result is labelled as not comparable
        when(listings.findById("L1")).thenReturn(Optional.of(listing(2)));
        when(analyses.findByApplicationIdAndCvVersionIdAndCriteriaVersionAndScoringVersion("a1", "cv1", 2, AnalysisBuilder.SCORING_VERSION))
                .thenReturn(Optional.empty());
        when(analyses.findFirstByApplicationIdOrderByComputedAtDesc("a1")).thenReturn(Optional.of(saved.getValue()));
        EvidenceResponse stale = svc.evidenceFor("a1", "c1");
        assertEquals("PENDING_REFRESH", stale.scoreStatus());
        assertNotNull(stale.message());
        assertEquals(1, stale.analysisCriteriaVersion());
        assertEquals(2, stale.listingCriteriaVersion());
    }

    @Test
    void anApplicationWithoutAVersionIsReportedAsLegacyNotInvented() {
        Application legacy = Application.builder().id("a1").listingId("L1").seekerId("s1").matchScore(55).build();
        when(applications.findById("a1")).thenReturn(Optional.of(legacy));
        when(listings.findById("L1")).thenReturn(Optional.of(listing(1)));
        EvidenceResponse r = service.evidenceFor("a1", "c1");
        assertEquals("LEGACY", r.scoreStatus());
        assertNotNull(r.message());
    }

    @Test
    void theAnalysisServiceCanNotSeeNamesPhotosOrAgesBecauseItNeverLoadsThem() {
        for (Field f : ApplicationAnalysisService.class.getDeclaredFields()) {
            String t = f.getType().getSimpleName();
            assertFalse(t.equals("UserRepository") || t.equals("SeekerProfileRepository"), "scoring must not read user data: " + t);
        }
    }
}
