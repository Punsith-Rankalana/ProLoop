package com.jobplatform.repository;

import com.jobplatform.model.ExamAttempt;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface ExamAttemptRepository extends MongoRepository<ExamAttempt, String> {

    Optional<ExamAttempt> findByExamIdAndSeekerId(String examId, String seekerId);

    List<ExamAttempt> findByExamId(String examId);

    List<ExamAttempt> findByListingId(String listingId);

    List<ExamAttempt> findBySeekerId(String seekerId);

    boolean existsByExamIdAndSeekerId(String examId, String seekerId);
}