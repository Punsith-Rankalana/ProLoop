package com.jobplatform.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ProjectDto {

    @NotBlank
    private String title;

    private String description;

    private String link;
}
