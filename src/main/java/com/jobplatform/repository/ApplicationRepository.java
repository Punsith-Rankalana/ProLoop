package com.jobplatform.repository;

import com.jobplatform.model.Application;
import com.jobplatform.model.ApplicationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface ApplicationRepository extends MongoRepository<Application, String> {

    List<Application> findBySeekerId(String seekerId);

    List<Application> findByListingId(String listingId);

    Page<Application> findByListingId(String listingId, Pageable pageable);

    Page<Application> findByListingIdAndStatusNot(String listingId, ApplicationStatus status, Pageable pageable);

    Page<Application> findByCvVersionId(String cvVersionId, Pageable pageable);

    boolean existsByListingIdAndSeekerId(String listingId, String seekerId);
}
