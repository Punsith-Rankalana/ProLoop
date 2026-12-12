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

    /**
     * The CURRENT ranking: not rejected, calculated and ready (CURRENT or NEEDS_REVIEW), against exactly this criteria version
     * and this scoring version. Nothing else counts towards the ranking.
     */
    @org.springframework.data.mongodb.repository.Query("{ 'listingId': ?0, 'status': { $ne: 'REJECTED' }, "
            + "'scoreStatus': { $in: ['CURRENT', 'NEEDS_REVIEW'] }, 'scoreCriteriaVersion': ?1, 'scoreScoringVersion': ?2 }")
    Page<Application> findRanked(String listingId, int criteriaVersion, int scoringVersion, Pageable pageable);

    @org.springframework.data.mongodb.repository.Query(value = "{ 'listingId': ?0, 'status': { $ne: 'REJECTED' }, "
            + "'scoreStatus': { $in: ['CURRENT', 'NEEDS_REVIEW'] }, 'scoreCriteriaVersion': ?1, 'scoreScoringVersion': ?2 }", count = true)
    long countRanked(String listingId, int criteriaVersion, int scoringVersion);

    /** Everything not rejected that is NOT in the current ranking: waiting for a CV reading, recalculating, or an older profile-based score. */
    @org.springframework.data.mongodb.repository.Query("{ 'listingId': ?0, 'status': { $ne: 'REJECTED' }, $nor: [ { "
            + "'scoreStatus': { $in: ['CURRENT', 'NEEDS_REVIEW'] }, 'scoreCriteriaVersion': ?1, 'scoreScoringVersion': ?2 } ] }")
    Page<Application> findNotRanked(String listingId, int criteriaVersion, int scoringVersion, Pageable pageable);

    @org.springframework.data.mongodb.repository.Query(value = "{ 'listingId': ?0, 'status': { $ne: 'REJECTED' }, $nor: [ { "
            + "'scoreStatus': { $in: ['CURRENT', 'NEEDS_REVIEW'] }, 'scoreCriteriaVersion': ?1, 'scoreScoringVersion': ?2 } ] }", count = true)
    long countNotRanked(String listingId, int criteriaVersion, int scoringVersion);

    Page<Application> findByCvVersionId(String cvVersionId, Pageable pageable);

    boolean existsByListingIdAndSeekerId(String listingId, String seekerId);
}
