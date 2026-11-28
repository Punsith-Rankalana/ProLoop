package com.jobplatform.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ExperienceDto {

    @NotBlank
    private String role;

    @NotBlank
    private String organization;

    private String duration;

    private String description;
}