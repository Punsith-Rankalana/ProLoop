package com.jobplatform.repository;

import com.jobplatform.model.CvExtraction;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CvExtractionRepository extends MongoRepository<CvExtraction, String> {
    Optional<CvExtraction> findByCvVersionId(String cvVersionId);

    /** A finished reading of identical content for the same seeker, reused instead of reading again. */
    Optional<CvExtraction> findFirstBySeekerIdAndContentHashAndStatusAndSchemaVersion(
            String seekerId, String contentHash, String status, int schemaVersion);

    List<CvExtraction> findTop50ByStatusAndNextAttemptAtLessThanEqual(String status, Instant now);

    List<CvExtraction> findTop50ByStatusAndStartedAtBefore(String status, Instant before);

    List<CvExtraction> findTop50ByStatusAndEnrichedFalseAndAttemptsLessThanAndNextAttemptAtLessThanEqual(
            String status, int attempts, Instant now);
}
