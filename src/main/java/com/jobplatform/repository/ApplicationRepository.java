package com.jobplatform.repository;

import com.jobplatform.model.Application;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface ApplicationRepository extends MongoRepository<Application, String> {

    List<Application> findBySeekerId(String seekerId);

    List<Application> findByListingId(String listingId);

    boolean existsByListingIdAndSeekerId(String listingId, String seekerId);
}
