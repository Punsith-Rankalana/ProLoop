package com.jobplatform.dto.request;

import com.jobplatform.model.Sector;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class ListingRequest {

    @NotBlank
    private String title;

    private String description;

    @NotNull
    private Sector sector;

    private List<String> requiredSkills;

    @Min(0)
    private int requiredExperienceYears;

    private String qualifications;
}
