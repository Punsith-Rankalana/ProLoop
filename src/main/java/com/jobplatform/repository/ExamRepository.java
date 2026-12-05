package com.jobplatform.repository;

import com.jobplatform.model.Exam;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface ExamRepository extends MongoRepository<Exam, String> {

    /** The newest version for a vacancy. */
    Optional<Exam> findFirstByListingIdOrderByVersionDesc(String listingId);

    boolean existsByListingId(String listingId);

    List<Exam> findByCompanyId(String companyId);
}
