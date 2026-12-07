package com.jobplatform.service.impl;

import com.jobplatform.dto.request.AssignExamRequest;
import com.jobplatform.dto.request.ExamRequest;
import com.jobplatform.dto.request.ReviewAttemptRequest;
import com.jobplatform.dto.request.SubmitAttemptRequest;
import com.jobplatform.dto.response.AssignExamResponse;
import com.jobplatform.dto.response.ExamAssignmentResponse;
import com.jobplatform.dto.response.ExamCompanyResponse;
import com.jobplatform.dto.response.ExamAttemptResponse;
import com.jobplatform.dto.response.ExamResponse;
import com.jobplatform.dto.response.QuestionResponse;
import com.jobplatform.dto.response.QuestionWithAnswerResponse;
import com.jobplatform.exam.ExamDraftValidator;
import com.jobplatform.exam.ExamMapping;
import com.jobplatform.exam.ExamScoring;
import com.jobplatform.exception.AlreadyAppliedException;
import com.jobplatform.exception.InvalidRequestException;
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
        List<ExamDraftValidator.Q> qs = request.getQuestions().stream().map(ExamMapping::fromRequest).collect(Collectors.toList());
        List<String> problems = ExamDraftValidator.problemsOf(qs);
        if (!problems.isEmpty()) {
            throw new InvalidRequestException(String.join(" ", problems));
        }
        return createExamFromDraft(companyId, listingId, request.getTitle(), request.getTimeLimitMinutes(),
                ExamMapping.toQuestions(qs), "MANUAL", null, null);
    }

    @Override
    public ExamResponse createExamFromDraft(String companyId, String listingId, String title, int timeLimitMinutes,
                                            List<Question> questions, String source, String duplicatedFromExamId, String draftId) {
        requireOwnedListing(listingId, companyId);

        // Never delete or modify an existing exam: it may already be assigned or attempted. Save the next version.
        int nextVersion = examRepository.findFirstByListingIdOrderByVersionDesc(listingId)
                .map(e -> e.getVersion() + 1).orElse(1);

        Exam exam = Exam.builder()
                .listingId(listingId)
                .companyId(companyId)
                .version(nextVersion)
                .title(title)
                .questions(questions)
                .timeLimitMinutes(timeLimitMinutes)
                .source(source)
                .duplicatedFromExamId(duplicatedFromExamId)
                .draftId(draftId)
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

        // Multiple choice is graded here. Open-ended answers wait for a recruiter, so they count as zero until then.
        List<ExamScoring.Spec> specs = new ArrayList<>();
        for (Question q : questions) {
            specs.add(new ExamScoring.Spec(ExamMapping.isMultipleChoice(q), ExamMapping.pointsOf(q), q.getCorrectOptionIndex()));
        }
        ExamScoring.Result graded = ExamScoring.grade(specs, answers);
        int openCount = (int) questions.stream().filter(q -> !ExamMapping.isMultipleChoice(q)).count();
        List<String> textAnswers = new ArrayList<>();
        for (int i = 0; i < questions.size(); i++) {
            String t = request.getTextAnswers() != null && i < request.getTextAnswers().size() ? request.getTextAnswers().get(i) : null;
            textAnswers.add(ExamMapping.isMultipleChoice(questions.get(i)) || t == null || t.isBlank() ? null : t.trim());
        }
        int score = graded.percent();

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
                .textAnswers(textAnswers)
                .autoPoints(graded.autoPoints())
                .totalPoints(graded.totalMax())
                .manualScores(new ArrayList<>())
                .reviewStatus(ExamScoring.reviewStatus(openCount, 0))
                .score(score)
                .correctCount(graded.correctCount())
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
                seekerName + " submitted an assessment for \u201c" + listingTitleForNotif + "\u201d" + (openCount > 0 ? " (written answers need review)" : ""),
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
        Map<String, Exam> examCache = new java.util.HashMap<>();
        return examAttemptRepository.findByListingId(listingId).stream()
                .sorted((a, b) -> {
                    int byScore = Integer.compare(b.getScore(), a.getScore());
                    return byScore != 0 ? byScore : String.valueOf(a.getId()).compareTo(String.valueOf(b.getId()));
                })
                .map(a -> withReviewItems(toAttemptResponse(a), a, examCache))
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
    public ExamAttemptResponse reviewAttempt(String companyId, String attemptId, ReviewAttemptRequest request) {
        ExamAttempt attempt = examAttemptRepository.findById(attemptId)
                .orElseThrow(() -> new ResourceNotFoundException("Attempt not found"));
        Exam exam = examRepository.findById(attempt.getExamId())
                .orElseThrow(() -> new ResourceNotFoundException("Attempt not found"));
        if (companyId == null || !companyId.equals(exam.getCompanyId())) {
            throw new ResourceNotFoundException("Attempt not found");
        }

        List<Question> questions = exam.getQuestions();
        Map<Integer, ManualScore> marks = new java.util.TreeMap<>();
        if (attempt.getManualScores() != null) {
            for (ManualScore m : attempt.getManualScores()) marks.put(m.getQuestionIndex(), m);
        }
        for (ReviewAttemptRequest.Item item : request.getScores()) {
            int i = item.getQuestionIndex();
            if (i < 0 || i >= questions.size() || ExamMapping.isMultipleChoice(questions.get(i))) {
                throw new InvalidRequestException("Question " + (i + 1) + " is not an open-ended question");
            }
            int max = ExamMapping.pointsOf(questions.get(i));
            if (item.getPoints() < 0 || item.getPoints() > max) {
                throw new InvalidRequestException("Question " + (i + 1) + ": points must be between 0 and " + max);
            }
            marks.put(i, ManualScore.builder().questionIndex(i).points(item.getPoints())
                    .comment(item.getComment() == null || item.getComment().isBlank() ? null : item.getComment().trim()).build());
        }

        int openCount = (int) questions.stream().filter(q -> !ExamMapping.isMultipleChoice(q)).count();
        int reviewedPoints = marks.values().stream().mapToInt(ManualScore::getPoints).sum();
        attempt.setManualScores(new ArrayList<>(marks.values()));
        attempt.setReviewStatus(ExamScoring.reviewStatus(openCount, marks.size()));
        attempt.setScore(ExamScoring.percent(attempt.getAutoPoints() + reviewedPoints, attempt.getTotalPoints()));
        attempt.setReviewedAt(java.time.Instant.now());
        examAttemptRepository.save(attempt);

        if (ExamScoring.REVIEWED.equals(attempt.getReviewStatus())) {
            notificationService.send(attempt.getSeekerId(), NotificationType.EXAM_REVIEWED,
                    "Your assessment has been marked", attempt.getId(), "/exams/my-attempts");
        }
        return withReviewItems(toAttemptResponse(attempt), attempt, new java.util.HashMap<>());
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

    /** Adds the rubric and answer key of the open-ended questions. Only ever used on recruiter endpoints. */
    private ExamAttemptResponse withReviewItems(ExamAttemptResponse r, ExamAttempt a, Map<String, Exam> cache) {
        Exam exam = cache.computeIfAbsent(a.getExamId(), id -> examRepository.findById(id).orElse(null));
        if (exam == null || exam.getQuestions() == null) return r;
        List<ExamAttemptResponse.ReviewItem> items = new ArrayList<>();
        for (int i = 0; i < exam.getQuestions().size(); i++) {
            Question q = exam.getQuestions().get(i);
            if (!ExamMapping.isMultipleChoice(q)) {
                items.add(new ExamAttemptResponse.ReviewItem(i, q.getText(), ExamMapping.pointsOf(q), q.getRubric(), q.getAnswerKey()));
            }
        }
        r.setReviewItems(items);
        return r;
    }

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
                    .options(q.getOptions() == null ? new ArrayList<>() : q.getOptions())
                    .correctOptionIndex(q.getCorrectOptionIndex())
                    .type(ExamMapping.isMultipleChoice(q) ? ExamDraftValidator.MCQ : ExamDraftValidator.OPEN)
                    .points(ExamMapping.pointsOf(q))
                    .rubric(q.getRubric())
                    .answerKey(q.getAnswerKey())
                    .skill(q.getSkill())
                    .build());
        }
        return ExamCompanyResponse.builder()
                .id(exam.getId())
                .listingId(exam.getListingId())
                .title(exam.getTitle())
                .version(exam.getVersion())
                .timeLimitMinutes(exam.getTimeLimitMinutes())
                .questionCount(qs.size())
                .source(exam.getSource())
                .totalPoints(qs.stream().mapToInt(ExamMapping::pointsOf).sum())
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
                    .options(q.getOptions() == null ? new ArrayList<>() : q.getOptions())
                    .type(ExamMapping.isMultipleChoice(q) ? ExamDraftValidator.MCQ : ExamDraftValidator.OPEN)
                    .points(ExamMapping.pointsOf(q))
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
                .textAnswers(a.getTextAnswers())
                .reviewStatus(a.getReviewStatus() == null ? ExamScoring.NONE : a.getReviewStatus())
                .autoPoints(a.getAutoPoints())
                .totalPoints(a.getTotalPoints())
                .manualScores(a.getManualScores())
                .score(a.getScore())
                .correctCount(a.getCorrectCount())
                .totalQuestions(a.getTotalQuestions())
                .submittedAt(a.getSubmittedAt())
                .build();
    }
}