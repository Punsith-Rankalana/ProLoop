package com.jobplatform.service;

import com.jobplatform.dto.request.AssignExamRequest;
import com.jobplatform.dto.request.ExamRequest;
import com.jobplatform.dto.request.ReviewAttemptRequest;
import com.jobplatform.dto.request.SubmitAttemptRequest;
import com.jobplatform.dto.response.AssignExamResponse;
import com.jobplatform.dto.response.ExamAssignmentResponse;
import com.jobplatform.dto.response.ExamAttemptResponse;
import com.jobplatform.dto.response.ExamCompanyResponse;
import com.jobplatform.dto.response.ExamResponse;

import java.util.List;
import java.util.Optional;

public interface ExamService {

    /**
     * Saves already-validated questions as a NEW, immutable exam version. Used for approved drafts. The company must own the
     * listing. A listing's earlier versions, their assignments and their attempts are never touched.
     */
    ExamResponse createExamFromDraft(String companyId, String listingId, String title, int timeLimitMinutes,
                                     List<com.jobplatform.model.Question> questions, String source,
                                     String duplicatedFromExamId, String draftId);

    /** Recruiter marks the open-ended answers of one attempt against the rubric. Only the exam's company may do this. */
    ExamAttemptResponse reviewAttempt(String companyId, String attemptId, ReviewAttemptRequest request);

    /** Saves the exam as a NEW version. Earlier versions, their assignments and their attempts are never changed or deleted. */
    ExamResponse createExam(String companyId, String listingId, ExamRequest request);

    /** The exam the seeker was assigned for this vacancy (answers masked), or empty when none is assigned. */
    Optional<ExamResponse> getExamForSeeker(String listingId, String seekerId);

    /** Recruiter view of the newest version, with answer keys. */
    Optional<ExamCompanyResponse> getExamForCompany(String listingId, String companyId);

    ExamAttemptResponse submitAttempt(String seekerId, String examId, SubmitAttemptRequest request);

    List<ExamAttemptResponse> getAttempts(String examId, String companyId);

    /** All attempts for a vacancy across every exam version. */
    List<ExamAttemptResponse> getAttemptsForListing(String listingId, String companyId);

    List<ExamAttemptResponse> getMyAttempts(String seekerId);

    Optional<ExamAttemptResponse> getMyAttempt(String seekerId, String examId);

    /** Assigns the newest exam version to shortlisted applicants of a vacancy the company owns. */
    AssignExamResponse assignExam(String companyId, String listingId, AssignExamRequest request);

    List<ExamAssignmentResponse> getAssignments(String listingId, String companyId);
}
