package com.jobplatform.repository;

import com.jobplatform.model.CompanyProfile;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface CompanyProfileRepository extends MongoRepository<CompanyProfile, String> {
    Optional<CompanyProfile> findByUserId(String userId);
}