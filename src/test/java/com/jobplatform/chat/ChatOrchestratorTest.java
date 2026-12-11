package com.jobplatform.chat;

import com.jobplatform.ai.ChatAgentService;
import com.jobplatform.ai.IntentInterpreter;
import com.jobplatform.dto.request.ChatActionRequest;
import com.jobplatform.dto.response.ChatReply;
import com.jobplatform.matching.LocationRules;
import com.jobplatform.matching.MatchingProperties;
import com.jobplatform.matching.SearchFilters;
import com.jobplatform.matching.VacancySearchService;
import com.jobplatform.model.*;
import com.jobplatform.repository.ChatSessionRepository;
import com.jobplatform.repository.ListingRepository;
import com.jobplatform.repository.SeekerProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatOrchestratorTest {

    @Mock VacancySearchService search;
    @Mock ListingRepository listings;
    @Mock SeekerProfileRepository profiles;
    @Mock ChatSessionRepository sessions;
    @Mock IntentInterpreter interpreter;
    @Mock ChatAgentService legacy;
    @Mock com.jobplatform.cv.CvVersionService cvVersions;
    @Mock com.jobplatform.repository.CvExtractionRepository extractions;
    ChatOrchestrator chat;
    final AtomicReference<ChatSession> stored = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        chat = new ChatOrchestrator(search, listings, profiles, sessions, interpreter, new MatchingProperties(), legacy, cvVersions, extractions);
        lenient().when(profiles.findByUserId("s1")).thenReturn(Optional.of(SeekerProfile.builder().userId("s1")
                .skills(List.of("Postman")).skillIds(List.of("postman")).country("Sri Lanka").build()));
        lenient().when(sessions.save(any(ChatSession.class))).thenAnswer(i -> {
            ChatSession s = i.getArgument(0);
            if (s.getId() == null) s.setId("sess1");
            stored.set(s);
            return s;
        });
        lenient().when(sessions.findByIdAndUserId(eq("sess1"), eq("s1"))).thenAnswer(i -> Optional.ofNullable(stored.get()));
    }

    private static VacancySearchService.Card card(String id, String title, boolean top) {
        return new VacancySearchService.Card(id, title, "Acme", Sector.JOB, null, null, null, null, null, 80, false, top,
                LocationRules.Fit.ELIGIBLE, List.of(), List.of(), List.of(), List.of(), null);
    }

    private static VacancySearchService.Result results(VacancySearchService.Card top, VacancySearchService.Card... rest) {
        return new VacancySearchService.Result(top, List.of(rest), 0, 5, rest.length, false, false, List.of(), null);
    }

    private void searchReturns(VacancySearchService.Result r) {
        when(search.search(any(SeekerProfile.class), any(SearchFilters.class), anyInt(), anyInt())).thenReturn(r);
    }

    private static Listing qa(String id, ListingStatus status) {
        return Listing.builder().id(id).title("QA Intern").companyName("Acme").sector(Sector.INTERNSHIP).status(status)
                .requiredSkills(List.of("Postman", "Jira")).requiredSkillIds(List.of("postman", "jira"))
                .preferredSkills(List.of("Selenium")).preferredSkillIds(List.of("selenium"))
                .roleFamilyIds(List.of("qa-testing")).openUntil(Instant.now().plus(10, ChronoUnit.DAYS)).build();
    }

    // ── no AI for quick actions and ordinary messages ────────────────────────

    @Test
    void quickActionsNeverTouchTheAiInterpreter() {
        searchReturns(results(card("a", "QA Intern", true), card("b", "Tester", false)));

        ChatReply find = chat.action("s1", null, ChatActionRequest.Action.FIND_MATCHES, null);
        ChatReply interns = chat.action("s1", "sess1", ChatActionRequest.Action.FIND_INTERNSHIPS, null);

        assertEquals(2, find.cards().size());
        assertFalse(find.usedAi());
        assertEquals("INTERNSHIP", interns.filters().sector());
        verifyNoInteractions(interpreter);
    }

    @Test
    void commonMessagesAreHandledByRulesWithZeroAiCalls() {
        searchReturns(results(card("a", "QA Intern", true)));
        String sid = null;
        for (String m : List.of("What jobs or internships match me?", "show me part-time roles", "remote only", "hello")) {
            sid = chat.handle("s1", sid, m, null).sessionId();
        }
        verifyNoInteractions(interpreter);
    }

    @Test
    void onlyAnUnplacedMessageAsksTheInterpreterOnceAndItsFiltersAreUsed() {
        when(interpreter.interpret(eq("s1"), anyString(), any(SearchFilters.class), anyBoolean()))
                .thenReturn(Optional.of(new Intent(Intent.Kind.FIND, null, EmploymentType.PART_TIME, null, null, false, null)));
        searchReturns(results(card("a", "QA Intern", true)));

        ChatReply r = chat.handle("s1", null, "is my cousin's startup any good, he says equity is huge", null);

        assertTrue(r.usedAi());
        verify(interpreter, times(1)).interpret(any(), any(), any(), anyBoolean());
        ArgumentCaptor<SearchFilters> f = ArgumentCaptor.forClass(SearchFilters.class);
        verify(search).search(any(SeekerProfile.class), f.capture(), anyInt(), anyInt());
        assertEquals(EmploymentType.PART_TIME, f.getValue().employmentType());
    }

    @Test
    void whenAiIsOffAnUnplacedMessageGetsHelpNotAnError() {
        when(interpreter.interpret(any(), any(), any(), anyBoolean())).thenReturn(Optional.empty());
        ChatReply r = chat.handle("s1", null, "is my cousin's startup any good, he says equity is huge", null);
        assertTrue(r.reply().contains("ProLoop assistant"));
        assertFalse(r.usedAi());
        verifyNoInteractions(search);
    }

    // ── filters survive follow-ups ───────────────────────────────────────────

    @Test
    void followUpsKeepThePreviousFilters() {
        searchReturns(results(card("a", "QA Intern", true)));
        ChatReply first = chat.handle("s1", null, "remote only", null);
        chat.handle("s1", first.sessionId(), "show me part-time roles", null);

        ArgumentCaptor<SearchFilters> f = ArgumentCaptor.forClass(SearchFilters.class);
        verify(search, times(2)).search(any(SeekerProfile.class), f.capture(), anyInt(), anyInt());
        SearchFilters second = f.getAllValues().get(1);
        assertEquals(WorkMode.REMOTE, second.workMode(), "remote only is preserved");
        assertEquals(EmploymentType.PART_TIME, second.employmentType());
    }

    // ── fit check and improvement ────────────────────────────────────────────

    @Test
    void checkMyFitWithNothingSelectedAsksWhichVacancyAndOffersChoices() {
        searchReturns(results(card("a", "QA Intern", true), card("b", "Tester", false)));
        ChatReply r = chat.handle("s1", null, "Check my fit", null);
        assertTrue(r.needsSelection());
        assertNull(r.fitReport());
        assertEquals(2, r.cards().size());
        assertTrue(r.reply().startsWith("Which vacancy"));
    }

    @Test
    void theSecondOneCanBeChosenFromTheLastResultsAndChecked() {
        searchReturns(results(card("a", "QA Intern", true), card("b", "Tester", false)));
        ChatReply found = chat.handle("s1", null, "find matches", null);
        when(listings.findById("b")).thenReturn(Optional.of(qa("b", ListingStatus.OPEN)));

        ChatReply r = chat.handle("s1", found.sessionId(), "check my fit for the second one", null);

        assertNotNull(r.fitReport());
        assertEquals("b", r.selected().id());
    }

    @Test
    void improveUsesTheSelectedVacancyAndGivesPracticalSteps() {
        when(listings.findById("L1")).thenReturn(Optional.of(qa("L1", ListingStatus.OPEN)));

        ChatReply r = chat.handle("s1", null, "What should I improve for this job?", "L1");

        assertFalse(r.needsSelection());
        assertEquals(List.of("Jira"), r.fitReport().needsAttention().stream().map(FitAdvisor.Item::label).toList());
        assertTrue(r.fitReport().couldStrengthen().get(0).detail().contains("login test covering valid and invalid credentials"));
        assertTrue(r.reply().contains("Jira"));
        assertTrue(r.reply().contains("Selenium"));
        verifyNoInteractions(interpreter, search);
    }

    @Test
    void aClosedVacancyIsReportedAsClosed() {
        when(listings.findById("L1")).thenReturn(Optional.of(qa("L1", ListingStatus.CLOSED)));
        ChatReply r = chat.handle("s1", null, "check my fit", "L1");
        assertTrue(r.reply().contains("closed"));
        assertNull(r.fitReport());
    }

    // ── what is stored ───────────────────────────────────────────────────────

    @Test
    void sessionKeepsPlainTurnsAndStateButNoProfileOrCvText() {
        searchReturns(results(card("a", "QA Intern", true)));
        chat.handle("s1", null, "find internships", null);
        ChatSession s = stored.get();
        assertEquals(2, s.getTurns().size());
        assertEquals("INTERNSHIP", s.getState().getSector().name());
        assertEquals(List.of("a"), s.getState().getLastResultIds());
        s.getTurns().forEach(t -> assertFalse(t.getText().contains("Postman")));
    }
}
