package com.jobplatform.service;

import com.jobplatform.dto.request.ExamRequest;
import com.jobplatform.dto.request.SubmitAttemptRequest;
import com.jobplatform.dto.response.ExamAttemptResponse;
import com.jobplatform.dto.response.ExamCompanyResponse;
import com.jobplatform.dto.response.ExamResponse;

import java.util.List;
import java.util.Optional;

public interface ExamService {

    ExamResponse createExam(String companyId, String listingId, ExamRequest request);

    Optional<ExamResponse> getExamForListing(String listingId);

    Optional<ExamCompanyResponse> getExamForCompany(String listingId, String companyId);

    ExamAttemptResponse submitAttempt(String seekerId, String examId, SubmitAttemptRequest request);

    List<ExamAttemptResponse> getAttempts(String examId, String companyId);

    List<ExamAttemptResponse> getMyAttempts(String seekerId);

    Optional<ExamAttemptResponse> getMyAttempt(String seekerId, String examId);
}