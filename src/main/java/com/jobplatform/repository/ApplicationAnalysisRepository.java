package com.jobplatform.repository;

import com.jobplatform.model.ApplicationAnalysis;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface ApplicationAnalysisRepository extends MongoRepository<ApplicationAnalysis, String> {
    Optional<ApplicationAnalysis> findByApplicationIdAndCvVersionIdAndCriteriaVersionAndScoringVersion(
            String applicationId, String cvVersionId, int criteriaVersion, int scoringVersion);

    Optional<ApplicationAnalysis> findFirstByApplicationIdOrderByComputedAtDesc(String applicationId);
}
