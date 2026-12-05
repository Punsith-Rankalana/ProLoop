package com.jobplatform.dto.response;

import com.jobplatform.listing.ListingDraft;

/** @param fromCache true when no new AI call was made for this request */
public record ExtractListingResponse(ListingDraft draft, boolean fromCache) {
}
