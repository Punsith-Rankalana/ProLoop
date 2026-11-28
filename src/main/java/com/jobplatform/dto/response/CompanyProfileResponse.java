package com.jobplatform.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@AllArgsConstructor
public class CompanyProfileResponse {
    private String id;
    private String userId;
    private String companyName;
    private String description;
    private String website;
    private String location;
}