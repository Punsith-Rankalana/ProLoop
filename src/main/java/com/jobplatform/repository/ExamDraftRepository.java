package com.jobplatform.repository;

import com.jobplatform.model.ExamDraft;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface ExamDraftRepository extends MongoRepository<ExamDraft, String> {

    Optional<ExamDraft> findByIdAndCompanyId(String id, String companyId);

    List<ExamDraft> findByCompanyIdAndListingIdOrderByUpdatedAtDesc(String companyId, String listingId);

    /** An unapproved draft made from the very same request: reused instead of generating again. */
    Optional<ExamDraft> findFirstByCompanyIdAndListingIdAndInputFingerprintAndApprovedExamIdIsNull(
            String companyId, String listingId, String inputFingerprint);
}
