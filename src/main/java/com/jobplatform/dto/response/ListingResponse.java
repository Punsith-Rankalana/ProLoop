package com.jobplatform.dto.response;

import com.jobplatform.model.ListingStatus;
import com.jobplatform.model.Sector;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ListingResponse {
    private String id;
    private String companyId;
    private String companyName;
    private String title;
    private String description;
    private Sector sector;
    private List<String> requiredSkills;
    private int requiredExperienceYears;
    private String qualifications;
    private ListingStatus status;
    private boolean hasExam;
    private Instant createdAt;
}