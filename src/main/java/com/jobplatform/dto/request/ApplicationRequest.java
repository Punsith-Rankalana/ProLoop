package com.jobplatform.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ApplicationRequest {

    @NotBlank
    private String listingId;

    private String coverNote;

    /** The CV version to submit. Required when the seeker already has CVs; see CvVersionService.resolveForApplication. */
    private String cvVersionId;
}