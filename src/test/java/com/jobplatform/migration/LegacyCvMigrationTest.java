package com.jobplatform.migration;

import com.jobplatform.model.Application;
import com.jobplatform.model.SeekerProfile;
import com.jobplatform.service.impl.LocalFileStorageServiceImpl;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.UpdateDefinition;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Real temporary folders, mocked database. */
@ExtendWith(MockitoExtension.class)
class LegacyCvMigrationTest {

    @TempDir Path tmp;
    @Mock MongoTemplate mongo;
    LocalFileStorageServiceImpl storage;
    Path publicCv;

    @BeforeEach
    void setUp() throws Exception {
        storage = new LocalFileStorageServiceImpl(tmp.resolve("uploads").toString(), tmp.resolve("private").toString());
        storage.init();
        publicCv = Files.createDirectories(tmp.resolve("uploads/cv"));
        lenient().when(mongo.exists(any(Query.class), eq("migrations"))).thenReturn(false);
    }

    private SeekerProfile legacyProfile() throws Exception {
        Files.writeString(publicCv.resolve("abc-123.pdf"), "%PDF-legacy");
        return SeekerProfile.builder().id("p1").userId("s1").cvUrl("/uploads/cv/abc-123.pdf").build();
    }

    private void profilesAre(SeekerProfile p) {
        when(mongo.find(any(Query.class), eq(SeekerProfile.class))).thenReturn(List.of(p), List.of());
    }

    // ── Phase 1: moving public CVs ───────────────────────────────────────────

    @Test
    void aSuccessfulMigrationMovesTheFileLinksTheProfileAndRecordsTheStep() throws Exception {
        profilesAre(legacyProfile());
        Phase1DataMigration m = new Phase1DataMigration(mongo, storage);

        assertTrue(m.stepOnce("p1-cv-private", m::moveLegacyCvs));

        assertFalse(Files.exists(publicCv.resolve("abc-123.pdf")), "the old public URL has nothing to serve");
        assertTrue(Files.exists(tmp.resolve("private/cv/abc-123.pdf")));
        ArgumentCaptor<UpdateDefinition> u = ArgumentCaptor.forClass(UpdateDefinition.class);
        verify(mongo).updateFirst(any(Query.class), u.capture(), eq(SeekerProfile.class));
        assertTrue(u.getValue().getUpdateObject().toString().contains("cvFileKey=cv/abc-123.pdf"));
        verify(mongo).insert(any(Document.class), eq("migrations"));
    }

    @Test
    void ifTheDatabaseFailsAfterTheMoveTheFileIsSafeAndTheStepIsNotRecorded() throws Exception {
        profilesAre(legacyProfile());
        when(mongo.updateFirst(any(Query.class), any(UpdateDefinition.class), eq(SeekerProfile.class))).thenThrow(new IllegalStateException("db down"));
        Phase1DataMigration m = new Phase1DataMigration(mongo, storage);

        assertFalse(m.stepOnce("p1-cv-private", m::moveLegacyCvs), "reported as not finished");

        assertFalse(Files.exists(publicCv.resolve("abc-123.pdf")), "old public URL still serves nothing");
        assertTrue(Files.exists(tmp.resolve("private/cv/abc-123.pdf")), "the file was moved, not lost");
        verify(mongo, never()).insert(any(Document.class), eq("migrations"));
    }

    @Test
    void aRetryFindsTheMovedFileFinishesTheLinkAndThenRecordsTheStep() throws Exception {
        SeekerProfile p = legacyProfile();
        profilesAre(p);
        when(mongo.updateFirst(any(Query.class), any(UpdateDefinition.class), eq(SeekerProfile.class)))
                .thenThrow(new IllegalStateException("db down")).thenReturn(null);
        Phase1DataMigration first = new Phase1DataMigration(mongo, storage);
        assertFalse(first.stepOnce("p1-cv-private", first::moveLegacyCvs));

        // restart: the profile still has only the legacy URL, the file is already private
        when(mongo.find(any(Query.class), eq(SeekerProfile.class))).thenReturn(List.of(p), List.of());
        Phase1DataMigration restarted = new Phase1DataMigration(mongo, storage);
        assertTrue(restarted.stepOnce("p1-cv-private", restarted::moveLegacyCvs));

        verify(mongo, times(2)).updateFirst(any(Query.class), any(UpdateDefinition.class), eq(SeekerProfile.class));
        verify(mongo, times(1)).insert(any(Document.class), eq("migrations"));
        assertTrue(Files.exists(tmp.resolve("private/cv/abc-123.pdf")));
    }

    @Test
    void aMissingFileIsReportedButDoesNotBlockTheStepForever() throws Exception {
        SeekerProfile ghost = SeekerProfile.builder().id("p2").userId("s2").cvUrl("/uploads/cv/gone.pdf").build();
        profilesAre(ghost);
        Phase1DataMigration m = new Phase1DataMigration(mongo, storage);
        assertTrue(m.moveLegacyCvs(), "nothing to move is not a failure to retry");
        verify(mongo, never()).updateFirst(any(Query.class), any(UpdateDefinition.class), eq(SeekerProfile.class));
    }

    @Test
    void otherPublicUploadsAreLeftAlone() throws Exception {
        Path logos = Files.createDirectories(tmp.resolve("uploads/logos"));
        Files.writeString(logos.resolve("logo.png"), "png");
        profilesAre(legacyProfile());
        new Phase1DataMigration(mongo, storage).moveLegacyCvs();
        assertTrue(Files.exists(logos.resolve("logo.png")));
    }

    // ── old applications with no verified submitted CV ───────────────────────

    @Test
    void theMigrationNeverAttachesTheProfilesCurrentCvToOldApplications() {
        // the whole of Phase 1 runs against the mock; individual steps may fail on it, which must not matter here
        new Phase1DataMigration(mongo, storage).run(null);

        ArgumentCaptor<UpdateDefinition> updates = ArgumentCaptor.forClass(UpdateDefinition.class);
        verify(mongo, atLeast(0)).updateMulti(any(Query.class), updates.capture(), eq("applications"));
        for (UpdateDefinition u : updates.getAllValues()) {
            assertFalse(u.getUpdateObject().toString().contains("cvFileKey"), "no CV is copied onto applications: " + u.getUpdateObject());
        }
    }

    // ── Phase 6: databases that already ran the old backfill ─────────────────

    private Application app(String id, String key, Instant appliedAt) {
        return Application.builder().id(id).seekerId("s1").listingId("L1").cvFileKey(key).cvVersionId(key == null ? null : "v-" + id)
                .appliedAt(appliedAt).build();
    }

    private String fileWithAge(Instant modified) throws Exception {
        String key = storage.privateStore().store("%PDF-x".getBytes(), "cv", "pdf");
        Files.setLastModifiedTime(storage.privateStore().resolve(key), FileTime.from(modified));
        return key;
    }

    @Test
    void reviewKeepsValidAttachmentsRemovesProvablyWrongOnesAndReportsTheRest() throws Exception {
        Instant applied = Instant.now().minusSeconds(200L * 86_400);
        String older = fileWithAge(applied.minusSeconds(86_400));          // existed before the application: plausible
        String newer = fileWithAge(applied.plusSeconds(30L * 86_400));     // uploaded a month AFTER applying: cannot be it
        Application valid = app("a1", older, applied);
        Application wrong = app("a2", newer, applied);
        Application ghost = app("a3", "cv/missing-file.pdf", applied);

        when(mongo.findById(eq("p1-cv-private"), eq(Document.class), eq("migrations"))).thenReturn(new Document("appliedAt", new Date()));
        when(mongo.findById(eq("p4-indexes"), eq(Document.class), eq("migrations"))).thenReturn(new Document("appliedAt", new Date()));
        when(mongo.find(any(Query.class), eq(Application.class))).thenReturn(List.of(valid, wrong, ghost), List.of());

        Phase6DataMigration m = new Phase6DataMigration(mongo, storage);
        assertTrue(m.reviewCvAttachments());

        ArgumentCaptor<UpdateDefinition> fixes = ArgumentCaptor.forClass(UpdateDefinition.class);
        verify(mongo, times(1)).updateFirst(any(Query.class), fixes.capture(), eq(Application.class));
        String fix = fixes.getValue().getUpdateObject().toString();
        assertTrue(fix.contains("cvFileKey") && fix.contains("scoreStatus=LEGACY"), "only the provably wrong one is detached: " + fix);
        verify(mongo, times(1)).remove(any(Query.class), eq(com.jobplatform.model.ApplicationAnalysis.class));

        ArgumentCaptor<Document> reported = ArgumentCaptor.forClass(Document.class);
        verify(mongo).save(reported.capture(), eq("migration_review"));
        assertEquals("a3", reported.getValue().getString("applicationId"), "the unprovable one is reported, not changed");
    }

    @Test
    void applicationsMadeWithVersionAwareCodeAreNeverSecondGuessed() throws Exception {
        String key = fileWithAge(Instant.now().plusSeconds(3600)); // a file time that would look wrong for an old application
        Application recent = app("a9", key, Instant.now());
        when(mongo.findById(eq("p1-cv-private"), eq(Document.class), eq("migrations"))).thenReturn(new Document("appliedAt", new Date(0)));
        when(mongo.findById(eq("p4-indexes"), eq(Document.class), eq("migrations"))).thenReturn(new Document("appliedAt", new Date(System.currentTimeMillis() - 86_400_000L)));
        when(mongo.find(any(Query.class), eq(Application.class))).thenReturn(List.of(recent), List.of());

        assertTrue(new Phase6DataMigration(mongo, storage).reviewCvAttachments());

        verify(mongo, never()).updateFirst(any(Query.class), any(UpdateDefinition.class), eq(Application.class));
        verify(mongo, never()).save(any(Document.class), eq("migration_review"));
    }

    @Test
    void aFailedFixKeepsTheStepOpenForRetry() throws Exception {
        Instant applied = Instant.now().minusSeconds(200L * 86_400);
        Application wrong = app("a2", fileWithAge(applied.plusSeconds(30L * 86_400)), applied);
        when(mongo.findById(eq("p1-cv-private"), eq(Document.class), eq("migrations"))).thenReturn(new Document("appliedAt", new Date()));
        when(mongo.findById(eq("p4-indexes"), eq(Document.class), eq("migrations"))).thenReturn(new Document("appliedAt", new Date()));
        when(mongo.find(any(Query.class), eq(Application.class))).thenReturn(List.of(wrong), List.of());
        when(mongo.updateFirst(any(Query.class), any(UpdateDefinition.class), eq(Application.class))).thenThrow(new IllegalStateException("db down"));

        Phase6DataMigration m = new Phase6DataMigration(mongo, storage);
        assertFalse(m.stepOnce("p6-cv-attachment-review", m::reviewCvAttachments));
        verify(mongo, never()).insert(any(Document.class), eq("migrations"));
    }
}
