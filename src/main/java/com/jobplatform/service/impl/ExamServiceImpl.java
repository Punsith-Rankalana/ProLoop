package com.jobplatform.service.impl;

import com.jobplatform.dto.request.AssignExamRequest;
import com.jobplatform.dto.request.ExamRequest;
import com.jobplatform.dto.request.SubmitAttemptRequest;
import com.jobplatform.dto.response.AssignExamResponse;
import com.jobplatform.dto.response.ExamAssignmentResponse;
import com.jobplatform.dto.response.ExamCompanyResponse;
import com.jobplatform.dto.response.ExamAttemptResponse;
import com.jobplatform.dto.response.ExamResponse;
import com.jobplatform.dto.response.QuestionResponse;
import com.jobplatform.dto.response.QuestionWithAnswerResponse;
import com.jobplatform.exception.AlreadyAppliedException;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.model.*;
import com.jobplatform.repository.*;
import com.jobplatform.service.ExamService;
import com.jobplatform.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.function.Function;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ExamServiceImpl implements ExamService {

    private final ExamRepository examRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final ListingRepository listingRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final ExamAssignmentRepository examAssignmentRepository;
    private final ApplicationRepository applicationRepository;

    /**
     * When false, the pre-assignment behaviour returns: any seeker can see and submit the newest exam.
     * Leave true. Set to false only while reviewing legacy data, then set it back (see the migration notes).
     */
    @Value("${app.access.exam-assignment-enforced:true}")
    private boolean assignmentEnforced;

    @Override
    public ExamResponse createExam(String companyId, String listingId, ExamRequest request) {
        Listing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found"));

        if (!listing.getCompanyId().equals(companyId)) {
            throw new ResourceNotFoundException("Listing not found");
        }

        // Never delete or modify an existing exam: it may already be assigned or attempted. Save the next version.
        int nextVersion = examRepository.findFirstByListingIdOrderByVersionDesc(listingId)
                .map(e -> e.getVersion() + 1).orElse(1);

        List<Question> questions = request.getQuestions().stream()
                .map(q -> Question.builder()
                        .text(q.getText())
                        .options(q.getOptions())
                        .correctOptionIndex(q.getCorrectOptionIndex())
                        .build())
                .collect(Collectors.toList());

        Exam exam = Exam.builder()
                .listingId(listingId)
                .companyId(companyId)
                .version(nextVersion)
                .title(request.getTitle())
                .questions(questions)
                .timeLimitMinutes(request.getTimeLimitMinutes())
                .build();

        examRepository.save(exam);
        return toSeekerResponse(exam);
    }

    @Override
    public Optional<ExamCompanyResponse> getExamForCompany(String listingId, String companyId) {
        return examRepository.findFirstByListingIdOrderByVersionDesc(listingId)
                .filter(exam -> exam.getCompanyId().equals(companyId))
                .map(this::toCompanyResponse);
    }

    @Override
    public Optional<ExamResponse> getExamForSeeker(String listingId, String seekerId) {
        if (!assignmentEnforced) {
            return examRepository.findFirstByListingIdOrderByVersionDesc(listingId).map(this::toSeekerResponse);
        }
        return examAssignmentRepository.findByListingIdAndSeekerId(listingId, seekerId)
                .flatMap(a -> examRepository.findById(a.getExamId()))
                .map(this::toSeekerResponse);
    }

    @Override
    public ExamAttemptResponse submitAttempt(String seekerId, String examId, SubmitAttemptRequest request) {
        Exam exam = examRepository.findById(examId)
                .orElseThrow(() -> new ResourceNotFoundException("Exam not found"));

        ExamAssignment assignment = examAssignmentRepository.findByExamIdAndSeekerId(examId, seekerId).orElse(null);
        if (assignmentEnforced && assignment == null) {
            // Same answer as a missing exam, so the exam's existence is not revealed.
            throw new ResourceNotFoundException("Exam not found");
        }

        if (examAttemptRepository.existsByExamIdAndSeekerId(examId, seekerId)
                || (assignment != null && assignment.getStatus() == AssignmentStatus.SUBMITTED)) {
            throw new AlreadyAppliedException("You have already submitted this exam");
        }

        List<Question> questions = exam.getQuestions();
        List<Integer> answers = request.getAnswers();

        // Score — count correct answers
        int correct = 0;
        for (int i = 0; i < Math.min(questions.size(), answers.size()); i++) {
            if (answers.get(i) != null && answers.get(i) == questions.get(i).getCorrectOptionIndex()) {
                correct++;
            }
        }

        int score = questions.isEmpty() ? 0
                : (int) Math.round((double) correct / questions.size() * 100);

        String seekerName = userRepository.findById(seekerId)
                .map(User::getName).orElse("Unknown");

        ExamAttempt attempt = ExamAttempt.builder()
                .examId(examId)
                .seekerId(seekerId)
                .seekerName(seekerName)
                .listingId(exam.getListingId())
                .examVersion(exam.getVersion())
                .applicationId(assignment == null ? null : assignment.getApplicationId())
                .answers(answers)
                .score(score)
                .correctCount(correct)
                .totalQuestions(questions.size())
                .build();

        examAttemptRepository.save(attempt);

        if (assignment != null) {
            assignment.setStatus(AssignmentStatus.SUBMITTED);
            examAssignmentRepository.save(assignment);
        }

        // Notify company of new submission
        String listingTitleForNotif = listingRepository.findById(exam.getListingId())
                .map(com.jobplatform.model.Listing::getTitle).orElse("a listing");
        notificationService.send(
                exam.getCompanyId(),
                NotificationType.EXAM_SUBMITTED,
                seekerName + " submitted an assessment for \u201c" + listingTitleForNotif + "\u201d",
                attempt.getId(),
                "/listings/" + exam.getListingId() + "/exam/attempts"
        );

        return toAttemptResponse(attempt);
    }

    @Override
    public List<ExamAttemptResponse> getAttempts(String examId, String companyId) {
        Exam exam = examRepository.findById(examId)
                .orElseThrow(() -> new ResourceNotFoundException("Exam not found"));

        if (!exam.getCompanyId().equals(companyId)) {
            throw new ResourceNotFoundException("Exam not found");
        }

        return examAttemptRepository.findByExamId(examId).stream()
                .sorted((a, b) -> Integer.compare(b.getScore(), a.getScore()))
                .map(this::toAttemptResponse)
                .collect(Collectors.toList());
    }

    @Override
    public List<ExamAttemptResponse> getAttemptsForListing(String listingId, String companyId) {
        requireOwnedListing(listingId, companyId);
        return examAttemptRepository.findByListingId(listingId).stream()
                .sorted((a, b) -> {
                    int byScore = Integer.compare(b.getScore(), a.getScore());
                    return byScore != 0 ? byScore : String.valueOf(a.getId()).compareTo(String.valueOf(b.getId()));
                })
                .map(this::toAttemptResponse)
                .collect(Collectors.toList());
    }

    @Override
    public AssignExamResponse assignExam(String companyId, String listingId, AssignExamRequest request) {
        Listing listing = requireOwnedListing(listingId, companyId);
        Exam exam = examRepository.findFirstByListingIdOrderByVersionDesc(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Create an exam for this listing first"));

        List<String> ids = new ArrayList<>(new LinkedHashSet<>(request.getApplicationIds()));
        Map<String, Application> found = applicationRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Application::getId, Function.identity()));

        List<ExamAssignmentResponse> assigned = new ArrayList<>();
        List<AssignExamResponse.Skipped> skipped = new ArrayList<>();

        for (String applicationId : ids) {
            Application app = found.get(applicationId);
            if (app == null || !listingId.equals(app.getListingId())) {
                skipped.add(new AssignExamResponse.Skipped(applicationId, "Not an application to this vacancy"));
                continue;
            }
            if (app.getStatus() != ApplicationStatus.SHORTLISTED) {
                skipped.add(new AssignExamResponse.Skipped(applicationId, "Applicant is not shortlisted"));
                continue;
            }
            if (examAssignmentRepository.findByListingIdAndSeekerId(listingId, app.getSeekerId()).isPresent()) {
                skipped.add(new AssignExamResponse.Skipped(applicationId, "Already assigned"));
                continue;
            }

            ExamAssignment assignment = examAssignmentRepository.save(ExamAssignment.builder()
                    .examId(exam.getId())
                    .examVersion(exam.getVersion())
                    .listingId(listingId)
                    .companyId(companyId)
                    .seekerId(app.getSeekerId())
                    .applicationId(app.getId())
                    .source("ASSIGNED_BY_RECRUITER")
                    .build());

            notificationService.send(
                    app.getSeekerId(),
                    NotificationType.EXAM_ASSIGNED,
                    "You have an assessment to complete for \u201c" + listing.getTitle() + "\u201d",
                    assignment.getId(),
                    "/listings/" + listingId + "/exam");

            assigned.add(toAssignmentResponse(assignment, null));
        }
        return AssignExamResponse.builder().assigned(assigned).skipped(skipped).build();
    }

    @Override
    public List<ExamAssignmentResponse> getAssignments(String listingId, String companyId) {
        requireOwnedListing(listingId, companyId);
        List<ExamAssignment> assignments = examAssignmentRepository.findByListingId(listingId);
        Map<String, String> names = userRepository.findAllById(
                        assignments.stream().map(ExamAssignment::getSeekerId).distinct().collect(Collectors.toList()))
                .stream().collect(Collectors.toMap(User::getId, User::getName, (a, b) -> a));
        return assignments.stream()
                .sorted((a, b) -> String.valueOf(a.getId()).compareTo(String.valueOf(b.getId())))
                .map(a -> toAssignmentResponse(a, names.get(a.getSeekerId())))
                .collect(Collectors.toList());
    }

    @Override
    public List<ExamAttemptResponse> getMyAttempts(String seekerId) {
        return examAttemptRepository.findBySeekerId(seekerId).stream()
                .sorted((a, b) -> b.getSubmittedAt().compareTo(a.getSubmittedAt()))
                .map(this::toAttemptResponse)
                .collect(Collectors.toList());
    }

    @Override
    public Optional<ExamAttemptResponse> getMyAttempt(String seekerId, String examId) {
        return examAttemptRepository.findByExamIdAndSeekerId(examId, seekerId)
                .map(this::toAttemptResponse);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Listing requireOwnedListing(String listingId, String companyId) {
        Listing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found"));
        if (companyId == null || !companyId.equals(listing.getCompanyId())) {
            throw new ResourceNotFoundException("Listing not found");
        }
        return listing;
    }

    private ExamAssignmentResponse toAssignmentResponse(ExamAssignment a, String seekerName) {
        return ExamAssignmentResponse.builder()
                .id(a.getId())
                .examId(a.getExamId())
                .examVersion(a.getExamVersion())
                .listingId(a.getListingId())
                .applicationId(a.getApplicationId())
                .seekerId(a.getSeekerId())
                .seekerName(seekerName)
                .status(a.getStatus())
                .assignedAt(a.getAssignedAt())
                .build();
    }

    private ExamCompanyResponse toCompanyResponse(Exam exam) {
        List<Question> qs = exam.getQuestions();
        List<QuestionWithAnswerResponse> questions = new ArrayList<>();
        for (int i = 0; i < qs.size(); i++) {
            Question q = qs.get(i);
            questions.add(QuestionWithAnswerResponse.builder()
                    .index(i)
                    .text(q.getText())
                    .options(q.getOptions())
                    .correctOptionIndex(q.getCorrectOptionIndex())
                    .build());
        }
        return ExamCompanyResponse.builder()
                .id(exam.getId())
                .listingId(exam.getListingId())
                .title(exam.getTitle())
                .version(exam.getVersion())
                .timeLimitMinutes(exam.getTimeLimitMinutes())
                .questionCount(qs.size())
                .createdAt(exam.getCreatedAt())
                .questions(questions)
                .build();
    }

    private ExamResponse toSeekerResponse(Exam exam) {
        List<QuestionResponse> questions = new ArrayList<>();
        List<Question> qs = exam.getQuestions();
        for (int i = 0; i < qs.size(); i++) {
            Question q = qs.get(i);
            questions.add(QuestionResponse.builder()
                    .index(i)
                    .text(q.getText())
                    .options(q.getOptions())
                    .build());
        }
        return ExamResponse.builder()
                .id(exam.getId())
                .listingId(exam.getListingId())
                .companyId(exam.getCompanyId())
                .title(exam.getTitle())
                .version(exam.getVersion())
                .timeLimitMinutes(exam.getTimeLimitMinutes())
                .questionCount(qs.size())
                .createdAt(exam.getCreatedAt())
                .questions(questions)
                .build();
    }

    private ExamAttemptResponse toAttemptResponse(ExamAttempt a) {
        String listingTitle = listingRepository.findById(a.getListingId())
                .map(com.jobplatform.model.Listing::getTitle)
                .orElse("");

        return ExamAttemptResponse.builder()
                .id(a.getId())
                .examId(a.getExamId())
                .seekerId(a.getSeekerId())
                .seekerName(a.getSeekerName())
                .listingId(a.getListingId())
                .listingTitle(listingTitle)
                .examVersion(a.getExamVersion())
                .answers(a.getAnswers())
                .score(a.getScore())
                .correctCount(a.getCorrectCount())
                .totalQuestions(a.getTotalQuestions())
                .submittedAt(a.getSubmittedAt())
                .build();
    }
}