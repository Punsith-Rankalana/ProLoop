package com.jobplatform.repository;

import com.jobplatform.model.Interview;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface InterviewRepository extends MongoRepository<Interview, String> {

    List<Interview> findBySeekerId(String seekerId);

    List<Interview> findByCompanyId(String companyId);

    List<Interview> findByListingId(String listingId);

    boolean existsByApplicationId(String applicationId);
}