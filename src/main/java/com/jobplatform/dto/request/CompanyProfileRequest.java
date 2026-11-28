package com.jobplatform.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class CompanyProfileRequest {

    @NotBlank
    private String companyName;

    private String description;

    private String website;

    private String location;
}
