package com.jobplatform.exam;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobplatform.ai.*;
import com.jobplatform.dto.request.GenerateExamRequest;
import com.jobplatform.dto.request.QuestionRequest;
import com.jobplatform.dto.request.UpdateExamDraftRequest;
import com.jobplatform.dto.response.ExamDraftResponse;
import com.jobplatform.dto.response.ExamResponse;
import com.jobplatform.exception.InvalidRequestException;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.model.*;
import com.jobplatform.repository.ExamDraftRepository;
import com.jobplatform.repository.ExamRepository;
import com.jobplatform.repository.ListingRepository;
import com.jobplatform.service.ExamService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.UpdateDefinition;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** No key, no network: the model is a mock. */
@ExtendWith(MockitoExtension.class)
class ExamGenerationServiceTest {

    static final String ANSWER = """
            {"title":"QA Intern assessment","questions":[
             {"type":"MULTIPLE_CHOICE","text":"What does an API test check?","options":["Responses","Colours","Printers"],"correctOptionIndex":0,"points":2,"skill":"API Testing"},
             {"type":"MULTIPLE_CHOICE","text":"Which tool sends API requests?","options":["Postman","Excel","Paint"],"correctOptionIndex":0,"points":2},
             {"type":"OPEN_ENDED","text":"Write 3 test cases for a login page.","points":6,
              "rubric":[{"criterion":"Valid login","points":2},{"criterion":"Invalid credentials","points":2},{"criterion":"Clear steps","points":2}],
              "answerKey":"Valid, invalid and empty-field cases with steps and expected results."}]}
            """;

    @Mock ExamDraftRepository drafts;
    @Mock ExamRepository exams;
    @Mock ListingRepository listings;
    @Mock ExamService examService;
    @Mock LlmClient llm;
    @Mock AiRateLimiter limiter;
    @Mock MongoTemplate mongo;
    AiUsageTracker usage = new AiUsageTracker();
    ExamGenerationService service;

    @BeforeEach
    void setUp() {
        service = new ExamGenerationService(drafts, exams, listings, examService, llm, limiter, usage, new ObjectMapper(), mongo);
        lenient().when(listings.findById("L1")).thenReturn(Optional.of(
                Listing.builder().id("L1").companyId("c1").title("QA Intern").category(JobCategory.QA_TESTING).build()));
        lenient().when(drafts.save(any(ExamDraft.class))).thenAnswer(i -> {
            ExamDraft d = i.getArgument(0);
            if (d.getId() == null) d.setId("d1");
            return d;
        });
    }

    private GenerateExamRequest request() {
        GenerateExamRequest r = new GenerateExamRequest();
        r.setListingId("L1");
        r.setSkills(List.of("Postman", "API Testing"));
        r.setDifficulty("easy");
        r.setQuestionCount(3);
        r.setQuestionTypes(List.of("MULTIPLE_CHOICE", "OPEN_ENDED"));
        r.setDurationMinutes(30);
        r.setInstructions("Keep it practical");
        return r;
    }

    private void modelReturns(String json) {
        when(llm.isEnabled()).thenReturn(true);
        when(limiter.tryAcquire("exam:c1")).thenReturn(true);
        when(llm.userText(any())).thenAnswer(i -> i.getArgument(0));
        when(llm.generate(any(), any(), any())).thenReturn(new LlmClient.LlmReply(null, json, List.of(), "STOP", null));
    }

    private ExamDraft draftWith(int n) {
        List<Question> qs = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            qs.add(Question.builder().type("MULTIPLE_CHOICE").text("Question " + i).options(new ArrayList<>(List.of("A", "B", "C")))
                    .correctOptionIndex(0).points(1).build());
        }
        return ExamDraft.builder().id("d1").companyId("c1").listingId("L1").title("QA").timeLimitMinutes(20).questions(qs)
                .params(GenerationParams.builder().difficulty("EASY").skills(List.of("Postman")).types(List.of("MULTIPLE_CHOICE")).questionCount(n).build())
                .source("AI").build();
    }

    // ── generate ─────────────────────────────────────────────────────────────

    @Test
    void generatingMakesADraftWithKeysAndRubricsAndNeverAnAssignableExam() {
        modelReturns(ANSWER);
        ExamDraftResponse r = service.generate("c1", request());

        assertEquals(3, r.questions().size());
        assertEquals("MULTIPLE_CHOICE", r.questions().get(0).getType());
        assertEquals(0, r.questions().get(0).getCorrectOptionIndex());
        assertEquals(3, r.questions().get(2).getRubric().size());
        assertNotNull(r.questions().get(2).getAnswerKey());
        assertNull(r.approvedExamId());
        assertFalse(r.reused());
        assertEquals(30, r.timeLimitMinutes());
        verify(examService, never()).createExamFromDraft(any(), any(), any(), anyInt(), any(), any(), any(), any());
    }

    @Test
    void theSameRequestReturnsTheEarlierDraftWithNoNewAiCall() {
        ExamDraft earlier = draftWith(2);
        when(drafts.findFirstByCompanyIdAndListingIdAndInputFingerprintAndApprovedExamIdIsNull(eq("c1"), eq("L1"), anyString()))
                .thenReturn(Optional.of(earlier));

        ExamDraftResponse r = service.generate("c1", request());

        assertTrue(r.reused());
        verify(llm, never()).generate(any(), any(), any());
        assertEquals(1, usage.get("exam-generation", "cache_hit"));
    }

    @Test
    void aChangedRequestIsADifferentFingerprint() {
        GenerateExamRequest a = request();
        GenerateExamRequest b = request();
        b.setDifficulty("HARD");
        Listing l = Listing.builder().id("L1").build();
        assertNotEquals(ExamGenerationService.fingerprint("L1", ExamGenerationService.clean(a, l)),
                ExamGenerationService.fingerprint("L1", ExamGenerationService.clean(b, l)));
        b.setDifficulty("easy");
        b.setSkills(List.of("api testing", "POSTMAN")); // same skills, different order and case
        assertEquals(ExamGenerationService.fingerprint("L1", ExamGenerationService.clean(a, l)),
                ExamGenerationService.fingerprint("L1", ExamGenerationService.clean(b, l)));
    }

    @Test
    void unusableQuestionsAreDroppedAndTheShortfallIsReported() {
        modelReturns("{\"questions\":[{\"type\":\"MULTIPLE_CHOICE\",\"text\":\"Good one?\",\"options\":[\"Yes\",\"No\"],\"correctOptionIndex\":0},"
                + "{\"type\":\"MULTIPLE_CHOICE\",\"text\":\"No key\",\"options\":[\"Yes\",\"No\"],\"correctOptionIndex\":9}]}");
        ExamDraftResponse r = service.generate("c1", request());
        assertEquals(1, r.questions().size());
        assertTrue(r.notes().stream().anyMatch(n -> n.contains("got 1")));
    }

    @Test
    void ifNothingUsableComesBackNoDraftIsSaved() {
        modelReturns("{\"questions\":[]}");
        assertThrows(AiUnavailableException.class, () -> service.generate("c1", request()));
        verify(drafts, never()).save(any());
    }

    @Test
    void withoutAKeyGenerationIsUnavailableButEditingByHandStillWorks() {
        when(llm.isEnabled()).thenReturn(false);
        assertThrows(AiUnavailableException.class, () -> service.generate("c1", request()));
        verify(llm, never()).generate(any(), any(), any());

        when(drafts.findByIdAndCompanyId("d1", "c1")).thenReturn(Optional.of(draftWith(1)));
        UpdateExamDraftRequest edit = new UpdateExamDraftRequest();
        edit.setTitle("My exam");
        QuestionRequest q = new QuestionRequest();
        q.setText("Hand written?");
        q.setOptions(List.of("Yes", "No"));
        edit.setQuestions(List.of(q));
        assertEquals("My exam", service.update("c1", "d1", edit).title());
    }

    @Test
    void twoIdenticalRequestsAtTheSameTimeShareOneAiCall() throws Exception {
        when(llm.isEnabled()).thenReturn(true);
        when(limiter.tryAcquire("exam:c1")).thenReturn(true);
        when(llm.userText(any())).thenAnswer(i -> i.getArgument(0));
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        when(llm.generate(any(), any(), any())).thenAnswer(i -> {
            entered.countDown();
            release.await(5, TimeUnit.SECONDS);
            return new LlmClient.LlmReply(null, ANSWER, List.of(), "STOP", null);
        });
        ExecutorService pool = Executors.newFixedThreadPool(2);
        Future<ExamDraftResponse> first = pool.submit(() -> service.generate("c1", request()));
        assertTrue(entered.await(5, TimeUnit.SECONDS));
        Future<ExamDraftResponse> second = pool.submit(() -> service.generate("c1", request()));
        Thread.sleep(200);
        release.countDown();
        assertFalse(first.get(5, TimeUnit.SECONDS).reused());
        assertTrue(second.get(5, TimeUnit.SECONDS).reused());
        verify(llm, times(1)).generate(any(), any(), any());
        pool.shutdownNow();
    }

    @Test
    void overTheRateLimitNoCallIsMade() {
        when(llm.isEnabled()).thenReturn(true);
        when(limiter.tryAcquire("exam:c1")).thenReturn(false);
        assertThrows(AiRateLimitException.class, () -> service.generate("c1", request()));
        verify(llm, never()).generate(any(), any(), any());
    }

    @Test
    void onlyTheJobTitleSkillsAndInstructionsAreSentToTheModel() {
        modelReturns(ANSWER);
        service.generate("c1", request());
        ArgumentCaptor<String> sent = ArgumentCaptor.forClass(String.class);
        verify(llm).userText(sent.capture());
        String prompt = sent.getValue();
        assertTrue(prompt.startsWith("Job title: QA Intern"));
        assertTrue(prompt.contains("Postman") && prompt.contains("Keep it practical"));
        assertTrue(prompt.contains("Multiple-choice questions: 2") && prompt.contains("Open-ended questions: 1"));
        assertTrue(prompt.length() < 800);
    }

    // ── regenerate one question ──────────────────────────────────────────────

    @Test
    void regeneratingReplacesOnlyThatQuestionWithOneAiCall() {
        ExamDraft d = draftWith(3);
        Question first = d.getQuestions().get(0), third = d.getQuestions().get(2);
        when(drafts.findByIdAndCompanyId("d1", "c1")).thenReturn(Optional.of(d));
        modelReturns("{\"type\":\"MULTIPLE_CHOICE\",\"text\":\"A brand new question?\",\"options\":[\"Yes\",\"No\",\"Maybe\"],\"correctOptionIndex\":1}");

        ExamDraftResponse r = service.regenerateQuestion("c1", "d1", 1, "make it harder");

        assertEquals("A brand new question?", r.questions().get(1).getText());
        assertSame(first, d.getQuestions().get(0));
        assertSame(third, d.getQuestions().get(2));
        verify(llm, times(1)).generate(any(), any(), any());
    }

    @Test
    void aBadReplacementLeavesTheQuestionAsItWas() {
        ExamDraft d = draftWith(2);
        when(drafts.findByIdAndCompanyId("d1", "c1")).thenReturn(Optional.of(d));
        modelReturns("{\"type\":\"MULTIPLE_CHOICE\",\"text\":\"Broken\",\"options\":[\"Only one\"],\"correctOptionIndex\":0}");
        assertThrows(AiUnavailableException.class, () -> service.regenerateQuestion("c1", "d1", 0, null));
        assertEquals("Question 0", d.getQuestions().get(0).getText());
    }

    @Test
    void anApprovedDraftCanNoLongerBeChanged() {
        ExamDraft d = draftWith(2);
        d.setApprovedExamId("e1");
        when(drafts.findByIdAndCompanyId("d1", "c1")).thenReturn(Optional.of(d));
        assertThrows(InvalidRequestException.class, () -> service.regenerateQuestion("c1", "d1", 0, null));
        UpdateExamDraftRequest edit = new UpdateExamDraftRequest();
        edit.setTitle("x");
        edit.setQuestions(List.of());
        assertThrows(InvalidRequestException.class, () -> service.update("c1", "d1", edit));
        verifyNoInteractions(llm);
    }

    // ── approve ──────────────────────────────────────────────────────────────

    private void claimWorks() {
        when(mongo.findAndModify(any(Query.class), any(UpdateDefinition.class), any(FindAndModifyOptions.class), eq(ExamDraft.class)))
                .thenAnswer(i -> draftWith(1));
    }

    @Test
    void approvingCreatesOneNewImmutableExamVersionFromTheDraft() {
        ExamDraft d = draftWith(2);
        when(drafts.findByIdAndCompanyId("d1", "c1")).thenReturn(Optional.of(d));
        claimWorks();
        when(examService.createExamFromDraft(any(), any(), any(), anyInt(), any(), any(), any(), any()))
                .thenReturn(ExamResponse.builder().id("e7").version(3).build());

        service.approve("c1", "d1");

        ArgumentCaptor<List<Question>> qs = ArgumentCaptor.forClass(List.class);
        verify(examService, times(1)).createExamFromDraft(eq("c1"), eq("L1"), eq("QA"), eq(20), qs.capture(), eq("AI_GENERATED"), any(), eq("d1"));
        assertEquals(2, qs.getValue().size());
        assertNotSame(d.getQuestions().get(0), qs.getValue().get(0), "the exam gets its own copy, so later draft edits cannot reach it");
    }

    @Test
    void approvingTwiceDoesNotCreateASecondVersion() {
        ExamDraft d = draftWith(1);
        d.setApprovedExamId("e7");
        when(drafts.findByIdAndCompanyId("d1", "c1")).thenReturn(Optional.of(d));
        when(exams.findById("e7")).thenReturn(Optional.of(Exam.builder().id("e7").version(3).build()));
        ExamDraftResponse r = service.approve("c1", "d1");
        assertEquals("e7", r.approvedExamId());
        assertEquals(3, r.approvedExamVersion());
        verifyNoInteractions(examService);
    }

    @Test
    void aDraftWithProblemsCannotBeApproved() {
        ExamDraft d = draftWith(2);
        d.getQuestions().get(1).setCorrectOptionIndex(9);
        when(drafts.findByIdAndCompanyId("d1", "c1")).thenReturn(Optional.of(d));
        InvalidRequestException e = assertThrows(InvalidRequestException.class, () -> service.approve("c1", "d1"));
        assertTrue(e.getMessage().contains("Question 2"));
        verifyNoInteractions(examService);
    }

    @Test
    void ifAnotherApprovalIsRunningNothingIsCreated() {
        when(drafts.findByIdAndCompanyId("d1", "c1")).thenReturn(Optional.of(draftWith(1)));
        when(mongo.findAndModify(any(Query.class), any(UpdateDefinition.class), any(FindAndModifyOptions.class), eq(ExamDraft.class))).thenReturn(null);
        assertThrows(InvalidRequestException.class, () -> service.approve("c1", "d1"));
        verifyNoInteractions(examService);
    }

    // ── duplicate and ownership ──────────────────────────────────────────────

    private Exam sourceExam() {
        List<Question> qs = new ArrayList<>();
        qs.add(Question.builder().type("MULTIPLE_CHOICE").text("What does an API test check?").options(new ArrayList<>(List.of("Responses", "Colours", "Printers")))
                .correctOptionIndex(0).points(2).skill("API Testing").build());
        qs.add(Question.builder().type("OPEN_ENDED").text("Write 3 test cases for a login page.").points(6).answerKey("Valid, invalid and empty-field cases.")
                .rubric(new ArrayList<>(List.of(new RubricCriterion("Valid login", 3), new RubricCriterion("Invalid credentials", 3)))).build());
        return Exam.builder().id("e1").companyId("c1").listingId("L1").version(2).title("QA v2").timeLimitMinutes(15).questions(qs).build();
    }

    private Listing owned(String id, ListingStatus status) {
        return Listing.builder().id(id).companyId("c1").title("Tester " + id).status(status)
                .openUntil(java.time.Instant.now().plusSeconds(86_400)).build();
    }

    @Test
    void copyingToAnotherVacancyMakesAnEditableDraftWithEverythingCopiedAndTouchesNoExam() {
        Exam e = sourceExam();
        when(exams.findById("e1")).thenReturn(Optional.of(e));
        when(listings.findById("L2")).thenReturn(Optional.of(owned("L2", ListingStatus.OPEN)));

        ExamDraftResponse r = service.duplicate("c1", "e1", "L2");

        assertEquals("L2", r.listingId());
        assertEquals("DUPLICATE", r.source());
        assertEquals(15, r.timeLimitMinutes());
        assertEquals(2, r.questions().size());
        assertEquals(2, r.questions().get(0).getPoints());
        assertEquals(0, r.questions().get(0).getCorrectOptionIndex());
        assertEquals("API Testing", r.questions().get(0).getSkill());
        assertEquals(6, r.questions().get(1).getPoints());
        assertEquals("Valid, invalid and empty-field cases.", r.questions().get(1).getAnswerKey());
        assertEquals(List.of("Valid login", "Invalid credentials"), r.questions().get(1).getRubric().stream().map(RubricCriterion::getCriterion).toList());
        assertNull(r.approvedExamId(), "a copy is a draft until the recruiter approves it");
        verify(examService, never()).createExamFromDraft(any(), any(), any(), anyInt(), any(), any(), any(), any());
        verify(exams, never()).save(any());
        verify(exams, never()).delete(any());
    }

    @Test
    void theOriginalExamVersionIsUnchangedEvenWhenTheCopyIsEditedLater() {
        Exam e = sourceExam();
        when(exams.findById("e1")).thenReturn(Optional.of(e));
        when(listings.findById("L2")).thenReturn(Optional.of(owned("L2", ListingStatus.OPEN)));
        ArgumentCaptor<ExamDraft> saved = ArgumentCaptor.forClass(ExamDraft.class);

        service.duplicate("c1", "e1", "L2");
        verify(drafts).save(saved.capture());
        ExamDraft copy = saved.getValue();
        copy.getQuestions().get(0).setText("Changed in the copy");
        copy.getQuestions().get(1).getRubric().get(0).setPoints(99);
        copy.getQuestions().get(0).getOptions().set(0, "Changed option");

        assertEquals(2, e.getVersion());
        assertEquals("What does an API test check?", e.getQuestions().get(0).getText(), "no shared question objects");
        assertEquals(3, e.getQuestions().get(1).getRubric().get(0).getPoints());
        assertEquals("Responses", e.getQuestions().get(0).getOptions().get(0));
    }

    @Test
    void aVacancyOwnedByAnotherCompanyIsRejectedAndNothingIsCreated() {
        when(exams.findById("e1")).thenReturn(Optional.of(sourceExam()));
        when(listings.findById("LX")).thenReturn(Optional.of(Listing.builder().id("LX").companyId("other-company").title("Not yours")
                .status(ListingStatus.OPEN).openUntil(java.time.Instant.now().plusSeconds(86_400)).build()));

        assertThrows(ResourceNotFoundException.class, () -> service.duplicate("c1", "e1", "LX"));

        verify(drafts, never()).save(any());
        verifyNoInteractions(examService);
    }

    @Test
    void aClosedOrExpiredVacancyCannotReceiveACopy() {
        when(exams.findById("e1")).thenReturn(Optional.of(sourceExam()));
        when(listings.findById("L3")).thenReturn(Optional.of(owned("L3", ListingStatus.CLOSED)));
        assertThrows(InvalidRequestException.class, () -> service.duplicate("c1", "e1", "L3"));

        Listing expired = owned("L4", ListingStatus.OPEN);
        expired.setOpenUntil(java.time.Instant.now().minusSeconds(30));
        when(listings.findById("L4")).thenReturn(Optional.of(expired));
        assertThrows(InvalidRequestException.class, () -> service.duplicate("c1", "e1", "L4"));
        verify(drafts, never()).save(any());
    }

    @Test
    void theCopyMustBeApprovedForItsOwnVacancyAndRecordsWhereItCameFrom() {
        when(exams.findById("e1")).thenReturn(Optional.of(sourceExam()));
        when(listings.findById("L2")).thenReturn(Optional.of(owned("L2", ListingStatus.OPEN)));
        ArgumentCaptor<ExamDraft> saved = ArgumentCaptor.forClass(ExamDraft.class);
        service.duplicate("c1", "e1", "L2");
        verify(drafts).save(saved.capture());
        ExamDraft copy = saved.getValue();
        copy.setId("d2");
        when(drafts.findByIdAndCompanyId("d2", "c1")).thenReturn(Optional.of(copy));
        when(mongo.findAndModify(any(Query.class), any(UpdateDefinition.class), any(FindAndModifyOptions.class), eq(ExamDraft.class))).thenAnswer(i -> copy);
        when(examService.createExamFromDraft(any(), any(), any(), anyInt(), any(), any(), any(), any()))
                .thenReturn(ExamResponse.builder().id("e9").version(1).build());

        service.approve("c1", "d2");

        verify(examService).createExamFromDraft(eq("c1"), eq("L2"), eq("QA v2"), eq(15), any(), eq("DUPLICATE"), eq("e1"), eq("d2"));
    }

    @Test
    void anotherCompanyCannotSeeUseOrDuplicateThem() {
        when(drafts.findByIdAndCompanyId("d1", "other")).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.get("other", "d1"));
        assertThrows(ResourceNotFoundException.class, () -> service.approve("other", "d1"));
        when(exams.findById("e1")).thenReturn(Optional.of(Exam.builder().id("e1").companyId("c1").build()));
        assertThrows(ResourceNotFoundException.class, () -> service.duplicate("other", "e1", "L1"));
        GenerateExamRequest r = request();
        assertThrows(ResourceNotFoundException.class, () -> service.generate("other", r));
        verifyNoInteractions(llm);
    }
}
