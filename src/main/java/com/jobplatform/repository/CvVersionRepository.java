package com.jobplatform.repository;

import com.jobplatform.model.CvVersion;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface CvVersionRepository extends MongoRepository<CvVersion, String> {
    List<CvVersion> findBySeekerIdOrderByVersionDesc(String seekerId);

    Optional<CvVersion> findFirstBySeekerIdOrderByVersionDesc(String seekerId);

    Optional<CvVersion> findBySeekerIdAndContentHash(String seekerId, String contentHash);

    long countBySeekerId(String seekerId);
}
