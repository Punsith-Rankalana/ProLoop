
package com.jobplatform.repository;

import com.jobplatform.model.Rating;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface RatingRepository extends MongoRepository<Rating, String> {

    List<Rating> findBySeekerId(String seekerId);

    boolean existsByInterviewIdAndReviewerId(String interviewId, String reviewerId);
}