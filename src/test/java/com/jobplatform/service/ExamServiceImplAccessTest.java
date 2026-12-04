package com.jobplatform.service;

import com.jobplatform.dto.request.AssignExamRequest;
import com.jobplatform.dto.request.ExamRequest;
import com.jobplatform.dto.request.QuestionRequest;
import com.jobplatform.dto.request.SubmitAttemptRequest;
import com.jobplatform.dto.response.AssignExamResponse;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.model.*;
import com.jobplatform.repository.*;
import com.jobplatform.service.impl.ExamServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExamServiceImplAccessTest {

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
        ReflectionTestUtils.setField(service, "assignmentEnforced", true); // @Value is not applied by plain Mockito
    }

    private Exam exam(int version) {
        return Exam.builder().id("e" + version).listingId("L1").companyId("c1").version(version)
                .title("QA").questions(List.of(Question.builder().text("q").options(List.of("a", "b")).correctOptionIndex(1).build()))
                .build();
    }

    private Listing listing() {
        return Listing.builder().id("L1").companyId("c1").title("QA Intern").build();
    }

    @Test
    void seekerWithoutAssignmentSeesNoExamAndCannotSubmit() {
        when(assignments.findByListingIdAndSeekerId("L1", "s1")).thenReturn(Optional.empty());
        assertTrue(service.getExamForSeeker("L1", "s1").isEmpty());

        when(exams.findById("e1")).thenReturn(Optional.of(exam(1)));
        when(assignments.findByExamIdAndSeekerId("e1", "s1")).thenReturn(Optional.empty());
        SubmitAttemptRequest req = new SubmitAttemptRequest();
        req.setAnswers(List.of(1));
        assertThrows(ResourceNotFoundException.class, () -> service.submitAttempt("s1", "e1", req));
        verify(attempts, never()).save(any());
    }

    @Test
    void assignedSeekerGetsTheAssignedVersionWithoutAnswerKeys() {
        when(assignments.findByListingIdAndSeekerId("L1", "s1")).thenReturn(Optional.of(
                ExamAssignment.builder().examId("e1").listingId("L1").seekerId("s1").build()));
        when(exams.findById("e1")).thenReturn(Optional.of(exam(1)));

        var view = service.getExamForSeeker("L1", "s1").orElseThrow();
        assertEquals("e1", view.getId());
        // The seeker-facing question type must not carry an answer key at all.
        assertThrows(NoSuchMethodException.class,
                () -> view.getQuestions().get(0).getClass().getMethod("getCorrectOptionIndex"));
    }

    @Test
    void editingCreatesANewVersionAndNeverDeletesOrChangesTheOldOne() {
        when(listings.findById("L1")).thenReturn(Optional.of(listing()));
        when(exams.findFirstByListingIdOrderByVersionDesc("L1")).thenReturn(Optional.of(exam(1)));
        ExamRequest request = new ExamRequest();
        request.setTitle("QA v2");
        QuestionRequest q = new QuestionRequest();
        q.setText("new");
        q.setOptions(List.of("a", "b"));
        request.setQuestions(List.of(q));

        service.createExam("c1", "L1", request);

        ArgumentCaptor<Exam> saved = ArgumentCaptor.forClass(Exam.class);
        verify(exams).save(saved.capture());
        assertEquals(2, saved.getValue().getVersion());
        assertNull(saved.getValue().getId(), "must be a new document, not an update of version 1");
        verify(exams, never()).delete(any());
        verify(exams, never()).deleteById(any());
    }

    @Test
    void onlyShortlistedApplicantsOfTheOwnersVacancyCanBeAssigned() {
        when(listings.findById("L1")).thenReturn(Optional.of(listing()));
        when(exams.findFirstByListingIdOrderByVersionDesc("L1")).thenReturn(Optional.of(exam(2)));
        Application shortlisted = Application.builder().id("a1").listingId("L1").seekerId("s1").status(ApplicationStatus.SHORTLISTED).build();
        Application pending = Application.builder().id("a2").listingId("L1").seekerId("s2").status(ApplicationStatus.PENDING).build();
        Application elsewhere = Application.builder().id("a3").listingId("OTHER").seekerId("s3").status(ApplicationStatus.SHORTLISTED).build();
        when(applications.findAllById(any())).thenReturn(List.of(shortlisted, pending, elsewhere));
        when(assignments.findByListingIdAndSeekerId("L1", "s1")).thenReturn(Optional.empty());
        when(assignments.save(any(ExamAssignment.class))).thenAnswer(i -> {
            ExamAssignment a = i.getArgument(0);
            a.setId("as1");
            return a;
        });
        AssignExamRequest req = new AssignExamRequest();
        req.setApplicationIds(List.of("a1", "a2", "a3", "missing"));

        AssignExamResponse out = service.assignExam("c1", "L1", req);

        assertEquals(1, out.getAssigned().size());
        assertEquals(2, out.getAssigned().get(0).getExamVersion());
        assertEquals(3, out.getSkipped().size());
    }

    @Test
    void anotherCompanyCannotAssign() {
        when(listings.findById("L1")).thenReturn(Optional.of(listing()));
        AssignExamRequest req = new AssignExamRequest();
        req.setApplicationIds(List.of("a1"));
        assertThrows(ResourceNotFoundException.class, () -> service.assignExam("c2", "L1", req));
        verify(assignments, never()).save(any());
    }
}
