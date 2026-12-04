package com.jobplatform.dto.request;

import com.jobplatform.listing.ListingDraft;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ExtractListingRequest {

    /** Client-generated id of the form the recruiter is filling in. The same draft reuses its result. */
    @NotBlank
    @Size(max = 64)
    private String draftKey;

    @Size(max = 200)
    private String title;

    @NotBlank
    @Size(max = 20000)
    private String description;

    /** Fields the recruiter has already set. They are returned unchanged and never overwritten by suggestions. */
    private ListingDraft confirmed;
}
