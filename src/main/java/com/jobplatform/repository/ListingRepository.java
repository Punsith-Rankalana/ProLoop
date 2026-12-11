package com.jobplatform.repository;

import com.jobplatform.model.Listing;
import com.jobplatform.model.ListingStatus;
import com.jobplatform.model.Sector;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface ListingRepository extends MongoRepository<Listing, String> {

    List<Listing> findByCompanyId(String companyId);

    List<Listing> findByStatus(ListingStatus status);

    List<Listing> findBySectorAndStatus(Sector sector, ListingStatus status);

    long countByStatus(ListingStatus status);

    /** Open listings still without a vector, in id order, for the bounded reindex. */
    Page<Listing> findByStatusAndEmbeddingHashIsNullAndIdGreaterThan(ListingStatus status, String afterId, Pageable pageable);
}
