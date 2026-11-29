package com.jobplatform.service.impl;

import com.jobplatform.dto.request.ExamRequest;
import com.jobplatform.dto.request.SubmitAttemptRequest;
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
import org.springframework.stereotype.Service;

import java.util.ArrayList;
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

    @Override
    public ExamResponse createExam(String companyId, String listingId, ExamRequest request) {
        Listing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found"));

        if (!listing.getCompanyId().equals(companyId)) {
            throw new ResourceNotFoundException("Listing not found");
        }

        // Replace any existing exam for this listing
        examRepository.findByListingId(listingId).ifPresent(examRepository::delete);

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
                .title(request.getTitle())
                .questions(questions)
                .timeLimitMinutes(request.getTimeLimitMinutes())
                .build();

        examRepository.save(exam);
        return toSeekerResponse(exam);
    }

    @Override
    public Optional<ExamCompanyResponse> getExamForCompany(String listingId, String companyId) {
        return examRepository.findByListingId(listingId)
                .filter(exam -> exam.getCompanyId().equals(companyId))
                .map(this::toCompanyResponse);
    }

    @Override
    public Optional<ExamResponse> getExamForListing(String listingId) {
        return examRepository.findByListingId(listingId)
                .map(this::toSeekerResponse);
    }

    @Override
    public ExamAttemptResponse submitAttempt(String seekerId, String examId, SubmitAttemptRequest request) {
        Exam exam = examRepository.findById(examId)
                .orElseThrow(() -> new ResourceNotFoundException("Exam not found"));

        if (examAttemptRepository.existsByExamIdAndSeekerId(examId, seekerId)) {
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
                .answers(answers)
                .score(score)
                .correctCount(correct)
                .totalQuestions(questions.size())
                .build();

        examAttemptRepository.save(attempt);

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
                .answers(a.getAnswers())
                .score(a.getScore())
                .correctCount(a.getCorrectCount())
                .totalQuestions(a.getTotalQuestions())
                .submittedAt(a.getSubmittedAt())
                .build();
    }
}