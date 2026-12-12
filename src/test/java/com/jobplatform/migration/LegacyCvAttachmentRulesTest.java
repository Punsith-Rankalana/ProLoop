package com.jobplatform.migration;

import com.jobplatform.migration.LegacyCvAttachmentRules.Verdict;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class LegacyCvAttachmentRulesTest {

    static final Instant APPLIED = Instant.parse("2026-03-10T10:00:00Z");
    static final Instant TRUST_UNTIL = Instant.parse("2026-12-01T00:00:00Z");

    @Test
    void aFileOlderThanTheApplicationCouldHaveBeenSubmittedSoItIsKept() {
        assertEquals(Verdict.VALID, LegacyCvAttachmentRules.classify(APPLIED, APPLIED.minusSeconds(86_400), TRUST_UNTIL));
        assertEquals(Verdict.VALID, LegacyCvAttachmentRules.classify(APPLIED, APPLIED.plusSeconds(60), TRUST_UNTIL), "within the clock margin");
    }

    @Test
    void aFileNewerThanTheApplicationCannotHaveBeenSubmittedWithItSoItIsWrong() {
        assertEquals(Verdict.INCORRECT, LegacyCvAttachmentRules.classify(APPLIED, APPLIED.plusSeconds(3600), TRUST_UNTIL));
        assertEquals(Verdict.INCORRECT, LegacyCvAttachmentRules.classify(APPLIED, Instant.parse("2026-08-01T00:00:00Z"), TRUST_UNTIL));
    }

    @Test
    void nothingIsDecidedWithoutUsableTimes() {
        assertEquals(Verdict.AMBIGUOUS, LegacyCvAttachmentRules.classify(null, APPLIED, TRUST_UNTIL), "no application date");
        assertEquals(Verdict.AMBIGUOUS, LegacyCvAttachmentRules.classify(APPLIED, null, TRUST_UNTIL), "file missing");
        assertEquals(Verdict.AMBIGUOUS, LegacyCvAttachmentRules.classify(APPLIED, TRUST_UNTIL.plusSeconds(1), TRUST_UNTIL),
                "a file time after the migration's own copy proves nothing");
    }
}
