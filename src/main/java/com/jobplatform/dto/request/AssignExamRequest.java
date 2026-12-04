package com.jobplatform.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class AssignExamRequest {

    /** Applications of shortlisted applicants to this vacancy. */
    @NotEmpty
    @Size(max = 100)
    private List<String> applicationIds;
}
