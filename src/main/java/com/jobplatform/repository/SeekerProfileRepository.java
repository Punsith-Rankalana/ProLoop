package com.jobplatform.repository;

import com.jobplatform.model.SeekerProfile;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SeekerProfileRepository extends MongoRepository<SeekerProfile, String> {
    Optional<SeekerProfile> findByUserId(String userId);

    /** Targeted lookup for the profiles of one page of applicants (uses the unique userId index). */
    List<SeekerProfile> findByUserIdIn(Collection<String> userIds);
}
