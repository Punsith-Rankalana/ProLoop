package com.jobplatform.repository;

import com.jobplatform.model.ListingExtraction;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface ListingExtractionRepository extends MongoRepository<ListingExtraction, String> {
    Optional<ListingExtraction> findByRecruiterIdAndDraftKey(String recruiterId, String draftKey);
}
