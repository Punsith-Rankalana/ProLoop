package com.jobplatform.chat;

import com.jobplatform.ai.ChatAgentService;
import com.jobplatform.ai.IntentInterpreter;
import com.jobplatform.cv.CvVersionService;
import com.jobplatform.dto.request.ChatActionRequest;
import com.jobplatform.dto.response.ChatReply;
import com.jobplatform.exception.InvalidRequestException;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.matching.MatchingProperties;
import com.jobplatform.matching.VacancySearchService;
import com.jobplatform.model.*;
import com.jobplatform.repository.ChatSessionRepository;
import com.jobplatform.repository.CvExtractionRepository;
import com.jobplatform.repository.ListingRepository;
import com.jobplatform.repository.SeekerProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** "Check my fit" and "What should I improve" with a chosen CV or the profile. No AI is involved in any of these. */
@ExtendWith(MockitoExtension.class)
class ChatCvEvidenceTest {

    @Mock VacancySearchService search;
    @Mock ListingRepository listings;
    @Mock SeekerProfileRepository profiles;
    @Mock ChatSessionRepository sessions;
    @Mock IntentInterpreter interpreter;
    @Mock ChatAgentService legacy;
    @Mock CvVersionService cvVersions;
    @Mock CvExtractionRepository extractions;
    ChatOrchestrator chat;
    final AtomicReference<ChatSession> stored = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        chat = new ChatOrchestrator(search, listings, profiles, sessions, interpreter, new MatchingProperties(), legacy, cvVersions, extractions);
        // The PROFILE says Postman and Jira. The CV says Selenium only, so the two sources give clearly different answers.
        lenient().when(profiles.findByUserId("s1")).thenReturn(Optional.of(SeekerProfile.builder().userId("s1")
                .skills(List.of("Postman", "Jira")).skillIds(List.of("postman", "jira")).country("Sri Lanka").build()));
        lenient().when(listings.findById("L1")).thenReturn(Optional.of(Listing.builder().id("L1").title("QA Intern").companyName("Acme")
                .sector(Sector.INTERNSHIP).status(ListingStatus.OPEN).openUntil(Instant.now().plus(10, ChronoUnit.DAYS))
                .requiredSkills(List.of("Postman", "Jira")).requiredSkillIds(List.of("postman", "jira"))
                .preferredSkills(List.of("Selenium")).preferredSkillIds(List.of("selenium")).roleFamilyIds(List.of("qa-testing")).build()));
        lenient().when(sessions.save(any(ChatSession.class))).thenAnswer(i -> {
            ChatSession s = i.getArgument(0);
            if (s.getId() == null) s.setId("sess1");
            stored.set(s);
            return s;
        });
        lenient().when(sessions.findByIdAndUserId(eq("sess1"), eq("s1"))).thenAnswer(i -> Optional.ofNullable(stored.get()));
    }

    private CvVersion version(String id, int n, String source) {
        return CvVersion.builder().id(id).seekerId("s1").version(n).source(source).originalName("qa-cv.pdf").build();
    }

    private CvExtraction ready(String versionId, boolean enriched) {
        return CvExtraction.builder().cvVersionId(versionId).status(CvExtraction.READY).readable(true).enriched(enriched)
                .content(CvContent.builder().skills(List.of("Selenium")).experience(List.of()).projects(List.of()).coursework(List.of()).build()).build();
    }

    private void cvIs(CvVersion v, CvExtraction ex) {
        when(cvVersions.requireOwn("s1", v.getId())).thenReturn(v);
        when(extractions.findByCvVersionId(v.getId())).thenReturn(Optional.ofNullable(ex));
    }

    // ── the chosen CV is what is compared ────────────────────────────────────

    @Test
    void aChosenCvIsComparedInsteadOfTheProfileAndTheAnswerSaysSo() {
        cvIs(version("cv2", 2, CvVersion.UPLOAD), ready("cv2", true));

        ChatReply r = chat.action("s1", null, ChatActionRequest.Action.CHECK_FIT, "L1", "CV", "cv2");

        assertEquals("CV", r.evidence().source());
        assertEquals("READY", r.evidence().status());
        assertTrue(r.evidence().label().startsWith("CV version 2 (uploaded file qa-cv.pdf)"), r.evidence().label());
        assertTrue(r.reply().startsWith("Based on CV version 2"), r.reply());
        assertEquals("CV version 2 (uploaded file qa-cv.pdf)", r.fitReport().source());
        // the CV shows Selenium but neither required skill; the profile (Postman, Jira) is NOT used
        assertTrue(r.fitReport().supported().stream().anyMatch(i -> i.label().startsWith("Selenium")));
        assertEquals(List.of("Postman", "Jira"), r.fitReport().needsAttention().stream().map(FitAdvisor.Item::label).toList());
        verifyNoInteractions(interpreter);
    }

    @Test
    void theProfileIsTheDefaultAndIsLabelledAsTheSource() {
        ChatReply r = chat.action("s1", null, ChatActionRequest.Action.CHECK_FIT, "L1");
        assertEquals("PROFILE", r.evidence().source());
        assertEquals("your profile", r.evidence().label());
        assertEquals(List.of(), r.fitReport().needsAttention().stream().map(FitAdvisor.Item::label).toList(), "profile has both required skills");
        assertTrue(r.reply().startsWith("Based on your profile"));
        verifyNoInteractions(cvVersions, extractions, interpreter);
    }

    @Test
    void theImproveQuestionUsesTheSameChosenCv() {
        cvIs(version("cv2", 2, CvVersion.BUILDER), ready("cv2", true));
        ChatReply r = chat.handle("s1", null, "What should I improve for this job?", "L1", "CV", "cv2");
        assertTrue(r.reply().contains("saved from your profile"), r.reply());
        assertTrue(r.reply().contains("Postman") && r.reply().contains("Jira"));
        assertEquals("CV", r.evidence().source());
        verifyNoInteractions(interpreter);
    }

    @Test
    void anotherSeekersCvCannotBeUsed() {
        when(cvVersions.requireOwn("s1", "theirs")).thenThrow(new ResourceNotFoundException("CV not found"));
        assertThrows(ResourceNotFoundException.class, () -> chat.action("s1", null, ChatActionRequest.Action.CHECK_FIT, "L1", "CV", "theirs"));
        verifyNoInteractions(search);
        verify(sessions, never()).save(any());
    }

    @Test
    void choosingACvWithoutSayingWhichOneIsRejected() {
        assertThrows(InvalidRequestException.class, () -> chat.action("s1", null, ChatActionRequest.Action.CHECK_FIT, "L1", "CV", null));
        assertThrows(InvalidRequestException.class, () -> chat.action("s1", null, ChatActionRequest.Action.CHECK_FIT, "L1", "SOMETHING", null));
    }

    // ── pending and unreadable CVs: show the status, offer the profile, never switch alone ──

    @Test
    void aCvThatIsStillBeingReadShowsItsStatusAndOffersAProfileCheckWithoutSwitching() {
        cvIs(version("cv3", 3, CvVersion.UPLOAD), CvExtraction.builder().cvVersionId("cv3").status(CvExtraction.PENDING).build());

        ChatReply first = chat.action("s1", null, ChatActionRequest.Action.CHECK_FIT, "L1", "CV", "cv3");

        assertNull(first.fitReport(), "nothing is scored from a CV that has not been read");
        assertEquals("PENDING", first.evidence().status());
        assertTrue(first.evidence().offerProfileCheck());
        assertTrue(first.reply().contains("still being read"));
        assertTrue(first.reply().contains("I have not switched to your profile"));
        assertTrue(first.suggestedActions().contains("Use my profile"));

        // asking again WITHOUT choosing anything stays on the CV
        ChatReply again = chat.action("s1", first.sessionId(), ChatActionRequest.Action.CHECK_FIT, "L1");
        assertEquals("CV", again.evidence().source());
        assertNull(again.fitReport());
    }

    @Test
    void anUnreadableCvIsReportedAsSuchAndOnlyTheSeekerCanSwitchToTheProfile() {
        cvIs(version("cv4", 4, CvVersion.UPLOAD), CvExtraction.builder().cvVersionId("cv4").status(CvExtraction.UNREADABLE).readable(false).build());

        ChatReply r = chat.action("s1", null, ChatActionRequest.Action.CHECK_FIT, "L1", "CV", "cv4");
        assertEquals("UNREADABLE", r.evidence().status());
        assertTrue(r.evidence().offerProfileCheck());
        assertNull(r.fitReport());

        // the seeker chooses the profile: now it is profile-based, and the choice is remembered
        ChatReply profileCheck = chat.action("s1", r.sessionId(), ChatActionRequest.Action.CHECK_FIT, "L1", "PROFILE", null);
        assertEquals("PROFILE", profileCheck.evidence().source());
        assertNotNull(profileCheck.fitReport());
        assertEquals("PROFILE", stored.get().getState().getEvidenceSource());
        verifyNoInteractions(interpreter);
    }

    @Test
    void aFileReadForSkillsOnlySaysWorkHistoryCouldNotBeChecked() {
        cvIs(version("cv5", 5, CvVersion.UPLOAD), ready("cv5", false));
        ChatReply r = chat.action("s1", null, ChatActionRequest.Action.CHECK_FIT, "L1", "CV", "cv5");
        assertTrue(r.reply().contains("Only skills were read from this file"), r.reply());
        assertNotNull(r.fitReport());
    }

    @Test
    void aCvChoiceIsRememberedForFollowUpsInTheSameConversation() {
        cvIs(version("cv2", 2, CvVersion.UPLOAD), ready("cv2", true));
        ChatReply first = chat.action("s1", null, ChatActionRequest.Action.CHECK_FIT, "L1", "CV", "cv2");
        ChatReply improve = chat.handle("s1", first.sessionId(), "What should I improve for this job?", null);
        assertEquals("CV", improve.evidence().source());
        assertTrue(improve.evidence().label().contains("version 2"));
    }
}
