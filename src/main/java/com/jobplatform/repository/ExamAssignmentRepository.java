package com.jobplatform.repository;

import com.jobplatform.model.ExamAssignment;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface ExamAssignmentRepository extends MongoRepository<ExamAssignment, String> {

    Optional<ExamAssignment> findByListingIdAndSeekerId(String listingId, String seekerId);

    Optional<ExamAssignment> findByExamIdAndSeekerId(String examId, String seekerId);

    List<ExamAssignment> findByListingId(String listingId);
}
