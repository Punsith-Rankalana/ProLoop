package com.jobplatform.cv;

import com.jobplatform.ai.AiUsageTracker;
import com.jobplatform.ai.CvStructuredExtractor;
import com.jobplatform.model.CvContent;
import com.jobplatform.model.CvExtraction;
import com.jobplatform.model.CvVersion;
import com.jobplatform.model.Experience;
import com.jobplatform.repository.CvExtractionRepository;
import com.jobplatform.repository.CvVersionRepository;
import com.jobplatform.service.FileStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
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

/** No file, no network, no AI key: the text extractor and the AI reader are mocks. */
@ExtendWith(MockitoExtension.class)
class CvExtractionServiceTest {

    static final String TEXT = "Skills: Postman, Selenium. QA Tester at Acme (Jan 2023 - Jan 2025) tested REST APIs with Postman.";

    @Mock CvExtractionRepository extractions;
    @Mock CvVersionRepository versions;
    @Mock FileStorageService storage;
    @Mock CvTextExtractor text;
    @Mock CvStructuredExtractor structured;
    @Mock ApplicationAnalysisService analysis;
    @Mock MongoTemplate mongo;
    AiUsageTracker usage = new AiUsageTracker();
    CvExtractionService service;

    @BeforeEach
    void setUp() {
        service = new CvExtractionService(extractions, versions, storage, text, structured, analysis, mongo, usage, Runnable::run);
    }

    private static CvVersion upload() {
        return CvVersion.builder().id("cv1").seekerId("s1").version(1).source(CvVersion.UPLOAD).fileKey("cv/a.pdf")
                .originalName("a.pdf").contentHash("h1").build();
    }

    private CvExtraction claimed(int attempts) {
        return CvExtraction.builder().id("ex1").cvVersionId("cv1").seekerId("s1").contentHash("h1").status(CvExtraction.RUNNING).attempts(attempts).build();
    }

    private void claimSucceeds(CvExtraction row) {
        when(mongo.findAndModify(any(Query.class), any(UpdateDefinition.class), any(FindAndModifyOptions.class), eq(CvExtraction.class))).thenReturn(row);
    }

    private void fileReadable() throws Exception {
        when(versions.findById("cv1")).thenReturn(Optional.of(upload()));
        when(storage.loadPrivate("cv/a.pdf")).thenReturn(new ByteArrayResource("pdf bytes".getBytes()));
        when(text.extract(any(), eq("pdf"))).thenReturn(TEXT);
    }

    // ── builder and cache: no reading at all ─────────────────────────────────

    @Test
    void aBuilderCvIsReadyAtOnceWithNoTextReadingAndNoAi() {
        CvVersion v = CvVersion.builder().id("cv9").seekerId("s1").source(CvVersion.BUILDER).contentHash("h9")
                .content(CvContent.builder().skills(List.of("Postman")).build()).build();
        when(extractions.findByCvVersionId("cv9")).thenReturn(Optional.empty());

        service.ensureExtraction(v);

        ArgumentCaptor<CvExtraction> saved = ArgumentCaptor.forClass(CvExtraction.class);
        verify(extractions).save(saved.capture());
        assertEquals(CvExtraction.READY, saved.getValue().getStatus());
        assertTrue(saved.getValue().isEnriched());
        verifyNoInteractions(text, structured, storage, mongo);
    }

    @Test
    void theSameFileForTheSameSeekerReusesTheCachedReadingWithZeroNewWork() {
        CvExtraction earlier = CvExtraction.builder().id("old").cvVersionId("cv0").seekerId("s1").contentHash("h1").status(CvExtraction.READY)
                .readable(true).enriched(true).content(CvContent.builder().skills(List.of("Postman")).build()).uncertainFields(List.of())
                .schemaVersion(CvExtraction.SCHEMA_VERSION).build();
        when(extractions.findByCvVersionId("cv1")).thenReturn(Optional.empty());
        when(extractions.findFirstBySeekerIdAndContentHashAndStatusAndSchemaVersion("s1", "h1", CvExtraction.READY, CvExtraction.SCHEMA_VERSION))
                .thenReturn(Optional.of(earlier));

        service.ensureExtraction(upload());

        ArgumentCaptor<CvExtraction> saved = ArgumentCaptor.forClass(CvExtraction.class);
        verify(extractions).save(saved.capture());
        assertEquals("cv1", saved.getValue().getCvVersionId());
        assertEquals(CvExtraction.READY, saved.getValue().getStatus());
        verifyNoInteractions(text, structured, storage);
        assertEquals(1, usage.get("cv-extraction", "cache_hit"));
    }

    @Test
    void askingTwiceForTheSameVersionStartsNothingTheSecondTime() {
        when(extractions.findByCvVersionId("cv1")).thenReturn(Optional.of(claimed(0)));
        service.ensureExtraction(upload());
        verify(extractions, never()).save(any());
    }

    // ── background reading ───────────────────────────────────────────────────

    @Test
    void duplicateRequestsDoTheWorkOnce() throws Exception {
        when(mongo.findAndModify(any(Query.class), any(UpdateDefinition.class), any(FindAndModifyOptions.class), eq(CvExtraction.class))).thenReturn(null);
        service.process("ex1");
        service.process("ex1");
        verifyNoInteractions(text, structured, storage, analysis);
        assertEquals(2, usage.get("cv-extraction", "duplicate_skipped"));
    }

    @Test
    void withoutAnAiKeyTheCvIsStillReadFromItsTextAndAnalysisIsTriggered() throws Exception {
        claimSucceeds(claimed(1));
        fileReadable();
        when(structured.extract(any(), any())).thenReturn(Optional.empty());
        when(structured.available()).thenReturn(false);

        service.process("ex1");

        ArgumentCaptor<CvExtraction> saved = ArgumentCaptor.forClass(CvExtraction.class);
        verify(extractions).save(saved.capture());
        CvExtraction r = saved.getValue();
        assertEquals(CvExtraction.READY, r.getStatus());
        assertTrue(r.isReadable());
        assertFalse(r.isEnriched());
        assertTrue(r.getContent().getSkills().containsAll(List.of("Postman", "Selenium")));
        assertTrue(r.getContent().getExcerpts().containsKey("postman"));
        assertTrue(r.getUncertainFields().contains("workHistory"));
        assertNull(r.getNextAttemptAt(), "no AI configured: nothing to retry");
        verify(analysis).refreshForCvVersion("cv1");
    }

    @Test
    void aValidatedAiReadingAddsWorkHistoryAndStopsRetries() throws Exception {
        claimSucceeds(claimed(1));
        fileReadable();
        var validated = new CvExtractionValidator.Validated(List.of("Postman"),
                List.of(Experience.builder().role("QA Tester").duration("Jan 2023 - Jan 2025").build()), List.of(), List.of(), List.of());
        when(structured.extract(eq("s1"), any())).thenReturn(Optional.of(validated));

        service.process("ex1");

        ArgumentCaptor<CvExtraction> saved = ArgumentCaptor.forClass(CvExtraction.class);
        verify(extractions).save(saved.capture());
        assertTrue(saved.getValue().isEnriched());
        assertEquals(1, saved.getValue().getContent().getExperience().size());
        assertNull(saved.getValue().getNextAttemptAt());
    }

    @Test
    void whenGeminiIsUnavailableTheCvIsStillUsableAndTheAiReadingIsRetriedLater() throws Exception {
        claimSucceeds(claimed(1));
        fileReadable();
        when(structured.extract(any(), any())).thenReturn(Optional.empty());
        when(structured.available()).thenReturn(true);

        service.process("ex1");

        ArgumentCaptor<CvExtraction> saved = ArgumentCaptor.forClass(CvExtraction.class);
        verify(extractions).save(saved.capture());
        assertEquals(CvExtraction.READY, saved.getValue().getStatus());
        assertFalse(saved.getValue().isEnriched());
        assertNotNull(saved.getValue().getNextAttemptAt(), "a later attempt is scheduled");
        verify(analysis).refreshForCvVersion("cv1");
    }

    @Test
    void anUnreadableFileIsMarkedUnreadableAndApplicationsAreFlaggedForReview() throws Exception {
        claimSucceeds(claimed(1));
        when(versions.findById("cv1")).thenReturn(Optional.of(upload()));
        when(storage.loadPrivate("cv/a.pdf")).thenReturn(new ByteArrayResource("scan".getBytes()));
        when(text.extract(any(), any())).thenThrow(new CvTextExtractor.UnreadableCvException("scanned image"));

        service.process("ex1");

        ArgumentCaptor<CvExtraction> saved = ArgumentCaptor.forClass(CvExtraction.class);
        verify(extractions).save(saved.capture());
        assertEquals(CvExtraction.UNREADABLE, saved.getValue().getStatus());
        assertFalse(saved.getValue().isReadable());
        verifyNoInteractions(structured);
        verify(analysis).refreshForCvVersion("cv1");
    }

    @Test
    void aCrashIsRetriedAFewTimesThenGivenUp() throws Exception {
        claimSucceeds(claimed(1));
        when(versions.findById("cv1")).thenReturn(Optional.of(upload()));
        when(storage.loadPrivate("cv/a.pdf")).thenThrow(new IllegalStateException("disk"));
        service.process("ex1");
        verify(mongo).updateFirst(any(Query.class), any(UpdateDefinition.class), eq(CvExtraction.class)); // back to PENDING with a delay
        verify(extractions, never()).save(any());

        claimSucceeds(claimed(CvExtraction.MAX_ATTEMPTS));
        service.process("ex1");
        ArgumentCaptor<CvExtraction> saved = ArgumentCaptor.forClass(CvExtraction.class);
        verify(extractions).save(saved.capture());
        assertEquals(CvExtraction.FAILED, saved.getValue().getStatus());
    }

    @Test
    void sweepingRequeuesOnlyDueAndStuckWork() throws Exception {
        CvExtraction due = claimed(0);
        due.setStatus(CvExtraction.PENDING);
        when(extractions.findTop50ByStatusAndNextAttemptAtLessThanEqual(eq(CvExtraction.PENDING), any())).thenReturn(List.of(due));
        when(extractions.findTop50ByStatusAndStartedAtBefore(eq(CvExtraction.RUNNING), any())).thenReturn(List.of());
        when(extractions.findTop50ByStatusAndEnrichedFalseAndAttemptsLessThanAndNextAttemptAtLessThanEqual(any(), anyInt(), any())).thenReturn(List.of());
        when(mongo.findAndModify(any(Query.class), any(UpdateDefinition.class), any(FindAndModifyOptions.class), eq(CvExtraction.class))).thenReturn(null);

        service.sweep();

        verify(mongo, times(1)).findAndModify(any(Query.class), any(UpdateDefinition.class), any(FindAndModifyOptions.class), eq(CvExtraction.class));
    }
}
