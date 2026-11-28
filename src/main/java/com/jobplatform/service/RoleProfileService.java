package com.jobplatform.service;

import com.jobplatform.model.Role;

import java.util.Set;

public interface RoleProfileService {
    Set<Role> getSupportedRoles();
    Object getProfileByUserId(String userId);
}