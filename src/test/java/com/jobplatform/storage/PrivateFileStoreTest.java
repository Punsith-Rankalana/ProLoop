package com.jobplatform.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class PrivateFileStoreTest {

    @TempDir
    Path tmp;

    @Test
    void storedFileIsInsidePrivateRootAndResolvable() throws Exception {
        PrivateFileStore store = new PrivateFileStore(tmp.resolve("private"));
        String key = store.store("%PDF-1.7 x".getBytes(), "cv", "pdf");
        assertTrue(key.startsWith("cv/") && key.endsWith(".pdf"));
        assertTrue(store.exists(key));
        assertTrue(store.resolve(key).startsWith(store.root()));
    }

    @Test
    void traversalAndMalformedKeysAreRejected() {
        PrivateFileStore store = new PrivateFileStore(tmp.resolve("private"));
        for (String bad : new String[]{"../secret", "cv/../../x.pdf", "/etc/passwd", "cv/a/b.pdf", "cv/x.pdf/", "cv\\x.pdf", "", null, "other/x.pdf"}) {
            assertNull(store.resolve(bad), "should reject: " + bad);
        }
    }

    @Test
    void legacyPublicCvIsMovedOutOfPublicDirAndMigrationIsRepeatable() throws Exception {
        Path publicCv = Files.createDirectories(tmp.resolve("uploads/cv"));
        Files.writeString(publicCv.resolve("abc-123.pdf"), "%PDF-legacy");
        PrivateFileStore store = new PrivateFileStore(tmp.resolve("private"));

        assertEquals("cv/abc-123.pdf", store.adoptLegacyCv(publicCv, "abc-123.pdf"));
        assertFalse(Files.exists(publicCv.resolve("abc-123.pdf")), "old public location must be empty");
        assertTrue(store.exists("cv/abc-123.pdf"));
        // second run: already moved, still reports the key, nothing breaks
        assertEquals("cv/abc-123.pdf", store.adoptLegacyCv(publicCv, "abc-123.pdf"));
    }

    @Test
    void unsafeLegacyNamesAndMissingFilesAreNotAdopted() throws Exception {
        Path publicCv = Files.createDirectories(tmp.resolve("uploads/cv"));
        PrivateFileStore store = new PrivateFileStore(tmp.resolve("private"));
        assertNull(store.adoptLegacyCv(publicCv, "../../etc/passwd"));
        assertNull(store.adoptLegacyCv(publicCv, "does-not-exist.pdf"));
    }

    @Test
    void sweepMovesUnreferencedFilesAndLeavesOtherPublicUploadsAlone() throws Exception {
        Path publicCv = Files.createDirectories(tmp.resolve("uploads/cv"));
        Path logos = Files.createDirectories(tmp.resolve("uploads/logos"));
        Files.writeString(publicCv.resolve("old1.pdf"), "a");
        Files.writeString(publicCv.resolve("old2.docx"), "b");
        Files.writeString(logos.resolve("logo.png"), "png");
        PrivateFileStore store = new PrivateFileStore(tmp.resolve("private"));

        assertEquals(2, store.sweepLegacyCvDir(publicCv));
        try (var left = Files.list(publicCv)) {
            assertEquals(0, left.count());
        }
        assertTrue(Files.exists(logos.resolve("logo.png")));
    }

    @Test
    void cvRulesCheckExtensionAndSignature() {
        assertTrue(CvFileRules.isAllowedExtension("pdf"));
        assertFalse(CvFileRules.isAllowedExtension("exe"));
        assertTrue(CvFileRules.signatureMatches("pdf", "%PDF-1".getBytes()));
        assertFalse(CvFileRules.signatureMatches("pdf", "<html>".getBytes()));
        assertEquals("application/pdf", CvFileRules.contentTypeForKey("cv/x.pdf"));
        assertEquals("application/octet-stream", CvFileRules.contentTypeForKey("cv/x.html"));
        assertEquals("cv", CvFileRules.sanitizeDisplayName("../../"));
    }
}
