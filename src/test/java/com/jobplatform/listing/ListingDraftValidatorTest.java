package com.jobplatform.listing;

import com.jobplatform.model.EmploymentType;
import com.jobplatform.model.WorkMode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ListingDraftValidatorTest {

    private static final String DESC = "We need a QA intern to write test cases and report bugs. "
            + "You will use Postman for API testing. Selenium is a plus. This is a part-time remote role.";

    @Test
    void validOutputIsKeptAndUnknownEnumsBecomeBlank() {
        ListingDraft d = ListingDraftValidator.validate(Map.of(
                "employmentType", "part_time", "workMode", "Remote", "category", "NOT_A_CATEGORY",
                "requiredExperienceYears", 0, "experienceRequired", false), DESC);
        assertEquals(EmploymentType.PART_TIME, d.employmentType());
        assertEquals(WorkMode.REMOTE, d.workMode());
        assertNull(d.category());
        assertEquals(0, d.requiredExperienceYears());
        assertEquals(Boolean.FALSE, d.experienceRequired());
    }

    @Test
    void skillsTheDescriptionNeverMentionsAreDropped() {
        ListingDraft d = ListingDraftValidator.validate(Map.of(
                "requiredSkills", List.of("Postman", "API Testing", "Kubernetes"),
                "preferredSkills", List.of("Selenium", "selenium webdriver")), DESC);
        assertEquals(List.of("Postman", "API Testing"), d.requiredSkills());
        assertEquals(List.of("Selenium"), d.preferredSkills(), "same skill twice keeps one");
    }

    @Test
    void ungroundedResponsibilitiesAndBadNumbersAreDropped() {
        ListingDraft d = ListingDraftValidator.validate(Map.of(
                "responsibilities", List.of("Write test cases for new features", "Lead the quantum division"),
                "requiredExperienceYears", 99), DESC);
        assertEquals(List.of("Write test cases for new features"), d.responsibilities());
        assertNull(d.requiredExperienceYears());
    }

    @Test
    void garbageInGivesAnEmptyDraftNotAnException() {
        ListingDraft d = ListingDraftValidator.validate(Map.of("requiredSkills", "not a list", "sector", 5), DESC);
        assertTrue(d.requiredSkills().isEmpty());
        assertNull(d.sector());
        assertTrue(ListingDraftValidator.validate(null, DESC).requiredSkills().isEmpty());
    }

    @Test
    void confirmedFieldsWinOverSuggestions() {
        ListingDraft suggestion = new ListingDraft(null, null, EmploymentType.PART_TIME, WorkMode.REMOTE, null, null,
                List.of(), List.of("Postman"), List.of(), List.of(), 2, "QA", true);
        ListingDraft confirmed = new ListingDraft(null, null, EmploymentType.FULL_TIME, null, null, null,
                List.of(), List.of(), List.of(), List.of(), null, null, null);
        ListingDraft m = ListingDraftValidator.merge(suggestion, confirmed);
        assertEquals(EmploymentType.FULL_TIME, m.employmentType(), "recruiter's choice kept");
        assertEquals(WorkMode.REMOTE, m.workMode(), "blank confirmed field takes the suggestion");
        assertEquals(List.of("Postman"), m.requiredSkills());
    }
}
