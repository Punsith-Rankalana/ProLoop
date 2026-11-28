package com.jobplatform.repository;

import com.jobplatform.model.SeekerProfile;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface SeekerProfileRepository extends MongoRepository<SeekerProfile, String> {
    Optional<SeekerProfile> findByUserId(String userId);
}
