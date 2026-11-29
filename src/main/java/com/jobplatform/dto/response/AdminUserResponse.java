package com.jobplatform.dto.response;

import com.jobplatform.model.Role;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AdminUserResponse {
    private String id;
    private String name;
    private String email;
    private Role role;
    private Instant createdAt;
}