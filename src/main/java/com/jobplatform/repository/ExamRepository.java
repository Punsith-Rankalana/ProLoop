package com.jobplatform.repository;

import com.jobplatform.model.Exam;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface ExamRepository extends MongoRepository<Exam, String> {

    /** The newest version for a vacancy. */
    Optional<Exam> findFirstByListingIdOrderByVersionDesc(String listingId);

    boolean existsByListingId(String listingId);

    /** Which of these listings have an exam, in ONE query. Only listingId is read, never the questions. */
    @org.springframework.data.mongodb.repository.Query(value = "{ 'listingId': { $in: ?0 } }", fields = "{ 'listingId': 1 }")
    List<Exam> findListingIdsByListingIdIn(java.util.Collection<String> listingIds);

    List<Exam> findByCompanyId(String companyId);
}
