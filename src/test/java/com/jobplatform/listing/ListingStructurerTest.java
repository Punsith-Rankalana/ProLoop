package com.jobplatform.listing;

import com.jobplatform.model.EmploymentType;
import com.jobplatform.model.JobCategory;
import com.jobplatform.model.WorkMode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ListingStructurerTest {

    @Test
    void preferredSkillsNeverRepeatRequiredOnes() {
        var s = ListingStructurer.structure("QA Engineer", null, List.of("Selenium", "JS"), List.of("javascript", "Postman"));
        assertEquals(List.of("selenium", "javascript"), s.requiredSkillIds());
        assertEquals(List.of("postman"), s.preferredSkillIds());
        assertEquals(List.of("qa-testing"), s.roleFamilyIds());
    }

    @Test
    void legacyListingGetsOnlySafeSuggestions() {
        var i = ListingStructurer.inferLegacy("Software Tester", "Fully remote, full-time role testing APIs.",
                List.of("Postman", "SQL"));
        assertEquals(WorkMode.REMOTE, i.workMode());
        assertEquals(EmploymentType.FULL_TIME, i.employmentType());
        assertEquals(JobCategory.QA_TESTING, i.category());
        assertEquals(List.of("postman", "sql"), i.structure().requiredSkillIds());
    }

    @Test
    void ambiguousLegacyTextStaysBlank() {
        var i = ListingStructurer.inferLegacy("Developer", "Remote or on-site, part-time or full-time possible.", List.of());
        assertNull(i.workMode());
        assertNull(i.employmentType());
        assertEquals(JobCategory.OTHER, i.category());
    }

    @Test
    void fingerprintIgnoresCaseAndWhitespaceOnlyWhenNormalised() {
        String a = ListingStructurer.fingerprint("1", ListingStructurer.normaliseText("  Test   API "));
        String b = ListingStructurer.fingerprint("1", ListingStructurer.normaliseText("test api"));
        String c = ListingStructurer.fingerprint("2", ListingStructurer.normaliseText("test api"));
        assertEquals(a, b);
        assertNotEquals(a, c);
    }
}
