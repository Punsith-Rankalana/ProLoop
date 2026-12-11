package com.jobplatform.service;

import com.jobplatform.dto.request.ListingRequest;
import com.jobplatform.dto.response.ListingResponse;
import com.jobplatform.model.Sector;

import java.util.List;

public interface ListingService {

    ListingResponse createListing(String companyId, ListingRequest request);

    List<ListingResponse> getCompanyListings(String companyId);

    /**
     * One page of open, not-yet-closed listings, newest first. Track, search words, open status and closing time are applied by
     * the database before the page is cut. Pass the returned cursor to get the next page.
     */
    com.jobplatform.dto.response.CursorPageResponse<ListingResponse> browseOpenListings(Sector sector, String search, String cursor, int size);

    ListingResponse getListing(String listingId);

    ListingResponse closeListing(String listingId, String companyId);

    /** Edits an open listing the company owns. When the matching criteria change, criteriaVersion goes up and scores refresh. */
    ListingResponse updateListing(String companyId, String listingId, ListingRequest request);
}