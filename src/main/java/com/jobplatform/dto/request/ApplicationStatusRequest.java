package com.jobplatform.dto.request;

import com.jobplatform.model.ApplicationStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ApplicationStatusRequest {

    @NotNull
    private ApplicationStatus status;
}
