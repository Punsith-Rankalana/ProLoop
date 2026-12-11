package com.jobplatform.exam;

import com.jobplatform.dto.request.AssignExamRequest;
import com.jobplatform.dto.request.ReviewAttemptRequest;
import com.jobplatform.dto.request.SubmitAttemptRequest;
import com.jobplatform.dto.response.AssignExamResponse;
import com.jobplatform.dto.response.ExamAttemptResponse;
import com.jobplatform.dto.response.ExamCompanyResponse;
import com.jobplatform.dto.response.ExamResponse;
import com.jobplatform.dto.response.QuestionResponse;
import com.jobplatform.exception.InvalidRequestException;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.model.*;
import com.jobplatform.repository.*;
import com.jobplatform.service.NotificationService;
import com.jobplatform.service.impl.ExamServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExamAttemptReviewTest {

    @Mock ExamRepository exams;
    @Mock ExamAttemptRepository attempts;
    @Mock ListingRepository listings;
    @Mock UserRepository users;
    @Mock NotificationService notifications;
    @Mock ExamAssignmentRepository assignments;
    @Mock ApplicationRepository applications;
    ExamServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ExamServiceImpl(exams, attempts, listings, users, notifications, assignments, applications);
        ReflectionTestUtils.setField(service, "assignmentEnforced", true);
        lenient().when(listings.findById("L1")).thenReturn(Optional.of(Listing.builder().id("L1").companyId("c1").title("QA Intern").build()));
        lenient().when(users.findById("s1")).thenReturn(Optional.of(User.builder().id("s1").name("Sam").build()));
        lenient().when(attempts.save(any(ExamAttempt.class))).thenAnswer(i -> {
            ExamAttempt a = i.getArgument(0);
            if (a.getId() == null) a.setId("att1");
            return a;
        });
    }

    private Exam mixedExam() {
        return Exam.builder().id("e1").listingId("L1").companyId("c1").version(1).title("QA").questions(List.of(
                Question.builder().type("MULTIPLE_CHOICE").text("MC").options(List.of("A", "B")).correctOptionIndex(1).points(2).build(),
                Question.builder().type("OPEN_ENDED").text("Write test cases").points(6).answerKey("Steps and results")
                        .rubric(List.of(new RubricCriterion("Steps", 3), new RubricCriterion("Results", 3))).build())).build();
    }

    private void assigned(Exam e) {
        when(exams.findById(e.getId())).thenReturn(Optional.of(e));
        when(assignments.findByExamIdAndSeekerId(e.getId(), "s1")).thenReturn(Optional.of(
                ExamAssignment.builder().examId(e.getId()).listingId("L1").seekerId("s1").applicationId("a1").build()));
    }

    private ExamAttemptResponse submit(Exam e, List<Integer> answers, List<String> text) {
        assigned(e);
        SubmitAttemptRequest r = new SubmitAttemptRequest();
        r.setAnswers(answers);
        r.setTextAnswers(text);
        return service.submitAttempt("s1", e.getId(), r);
    }

    // ── grading ──────────────────────────────────────────────────────────────

    @Test
    void anExamOfOnlyMultipleChoiceScoresExactlyAsBeforeAndNeedsNoReview() {
        Exam old = Exam.builder().id("e2").listingId("L1").companyId("c1").version(1).title("Old").questions(List.of(
                Question.builder().text("Q1").options(List.of("A", "B")).correctOptionIndex(0).build(),   // no type, no points: legacy shape
                Question.builder().text("Q2").options(List.of("A", "B")).correctOptionIndex(1).build(),
                Question.builder().text("Q3").options(List.of("A", "B")).correctOptionIndex(1).build())).build();
        ExamAttemptResponse r = submit(old, Arrays.asList(0, 1, 0), null);
        assertEquals(67, r.getScore());
        assertEquals(2, r.getCorrectCount());
        assertEquals("NONE", r.getReviewStatus());
    }

    @Test
    void writtenAnswersAreSavedAndTheScoreIsProvisionalUntilReviewed() {
        ExamAttemptResponse r = submit(mixedExam(), Arrays.asList(1, null), Arrays.asList(null, "1. open login 2. enter valid details"));
        assertEquals(25, r.getScore(), "2 of 8 points: the written answer counts as zero for now");
        assertEquals("PENDING", r.getReviewStatus());
        assertEquals("1. open login 2. enter valid details", r.getTextAnswers().get(1));
        assertNull(r.getTextAnswers().get(0));
        ArgumentCaptor<String> msg = ArgumentCaptor.forClass(String.class);
        verify(notifications).send(eq("c1"), eq(NotificationType.EXAM_SUBMITTED), msg.capture(), anyString(), anyString());
        assertTrue(msg.getValue().contains("need review"));
    }

    @Test
    void aMultipleChoiceQuestionCannotCarryAWrittenAnswer() {
        ExamAttemptResponse r = submit(mixedExam(), Arrays.asList(1, null), Arrays.asList("sneaky text", "real answer"));
        assertNull(r.getTextAnswers().get(0));
    }

    // ── review ───────────────────────────────────────────────────────────────

    private ExamAttempt submitted() {
        return ExamAttempt.builder().id("att1").examId("e1").seekerId("s1").listingId("L1").autoPoints(2).totalPoints(8).score(25)
                .manualScores(new ArrayList<>()).reviewStatus("PENDING").build();
    }

    private ReviewAttemptRequest review(int question, int points) {
        ReviewAttemptRequest r = new ReviewAttemptRequest();
        ReviewAttemptRequest.Item i = new ReviewAttemptRequest.Item();
        i.setQuestionIndex(question);
        i.setPoints(points);
        r.setScores(List.of(i));
        return r;
    }

    @Test
    void markingTheOpenAnswerCompletesTheScoreAndTellsTheCandidate() {
        when(attempts.findById("att1")).thenReturn(Optional.of(submitted()));
        when(exams.findById("e1")).thenReturn(Optional.of(mixedExam()));

        ExamAttemptResponse r = service.reviewAttempt("c1", "att1", review(1, 5));

        assertEquals(88, r.getScore(), "(2 + 5) of 8 points");
        assertEquals("REVIEWED", r.getReviewStatus());
        verify(notifications).send(eq("s1"), eq(NotificationType.EXAM_REVIEWED), anyString(), anyString(), anyString());
    }

    @Test
    void reviewCannotAwardMoreThanTheQuestionIsWorthOrMarkAMultipleChoiceQuestion() {
        when(attempts.findById("att1")).thenReturn(Optional.of(submitted()));
        when(exams.findById("e1")).thenReturn(Optional.of(mixedExam()));
        assertThrows(InvalidRequestException.class, () -> service.reviewAttempt("c1", "att1", review(1, 7)));
        assertThrows(InvalidRequestException.class, () -> service.reviewAttempt("c1", "att1", review(0, 1)));
        assertThrows(InvalidRequestException.class, () -> service.reviewAttempt("c1", "att1", review(5, 1)));
        verify(attempts, never()).save(any());
    }

    @Test
    void onlyTheExamsCompanyCanReview() {
        when(attempts.findById("att1")).thenReturn(Optional.of(submitted()));
        when(exams.findById("e1")).thenReturn(Optional.of(mixedExam()));
        assertThrows(ResourceNotFoundException.class, () -> service.reviewAttempt("someone-else", "att1", review(1, 3)));
        verify(attempts, never()).save(any());
    }

    // ── what each side can see ───────────────────────────────────────────────

    @Test
    void candidatesNeverSeeAnswerKeysOrRubrics() {
        when(exams.findById("e1")).thenReturn(Optional.of(mixedExam()));
        when(assignments.findByListingIdAndSeekerId("L1", "s1")).thenReturn(Optional.of(ExamAssignment.builder().examId("e1").build()));
        ExamResponse view = service.getExamForSeeker("L1", "s1").orElseThrow();
        for (String forbidden : List.of("getCorrectOptionIndex", "getRubric", "getAnswerKey")) {
            assertThrows(NoSuchMethodException.class, () -> QuestionResponse.class.getMethod(forbidden), forbidden);
        }
        assertEquals("OPEN_ENDED", view.getQuestions().get(1).getType());
        assertEquals(6, view.getQuestions().get(1).getPoints());
    }

    @Test
    void theRecruiterViewKeepsKeysAndRubrics() {
        when(exams.findFirstByListingIdOrderByVersionDesc("L1")).thenReturn(Optional.of(mixedExam()));
        ExamCompanyResponse r = service.getExamForCompany("L1", "c1").orElseThrow();
        assertEquals(1, r.getQuestions().get(0).getCorrectOptionIndex());
        assertEquals(2, r.getQuestions().get(1).getRubric().size());
        assertEquals("Steps and results", r.getQuestions().get(1).getAnswerKey());
        assertEquals(8, r.getTotalPoints());
    }

    // ── one approved exam, many candidates ───────────────────────────────────

    @Test
    void theSameApprovedVersionIsAssignedToEverySelectedShortlistedApplicant() {
        Exam approved = mixedExam();
        approved.setVersion(4);
        when(exams.findFirstByListingIdOrderByVersionDesc("L1")).thenReturn(Optional.of(approved));
        List<Application> apps = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            apps.add(Application.builder().id("a" + i).listingId("L1").seekerId("s" + i).status(ApplicationStatus.SHORTLISTED).build());
            when(assignments.findByListingIdAndSeekerId("L1", "s" + i)).thenReturn(Optional.empty());
        }
        when(applications.findAllById(any())).thenReturn(apps);
        when(assignments.save(any(ExamAssignment.class))).thenAnswer(i -> {
            ExamAssignment a = i.getArgument(0);
            a.setId("as-" + a.getSeekerId());
            return a;
        });
        AssignExamRequest req = new AssignExamRequest();
        req.setApplicationIds(List.of("a1", "a2", "a3"));

        AssignExamResponse out = service.assignExam("c1", "L1", req);

        assertEquals(3, out.getAssigned().size());
        out.getAssigned().forEach(a -> assertEquals("e1", a.getExamId()));
        out.getAssigned().forEach(a -> assertEquals(4, a.getExamVersion()));
        verify(exams, never()).save(any());
    }

    @Test
    void aCopiedDraftCannotBeAssignedUntilItHasBeenApprovedForTheVacancy() {
        // vacancy L2 only has a copied DRAFT: there is no exam in "exams" for it yet
        when(listings.findById("L2")).thenReturn(Optional.of(Listing.builder().id("L2").companyId("c1").title("Tester").build()));
        when(exams.findFirstByListingIdOrderByVersionDesc("L2")).thenReturn(Optional.empty());
        AssignExamRequest req = new AssignExamRequest();
        req.setApplicationIds(List.of("a1"));

        assertThrows(ResourceNotFoundException.class, () -> service.assignExam("c1", "L2", req));

        verify(assignments, never()).save(any());
    }
}
