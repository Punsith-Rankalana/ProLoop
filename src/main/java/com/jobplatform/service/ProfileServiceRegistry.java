package com.jobplatform.service;

import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.model.Role;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class ProfileServiceRegistry {

    private final Map<Role, RoleProfileService> serviceMap;

    public ProfileServiceRegistry(List<RoleProfileService> services) {
        serviceMap = new HashMap<>();
        for (RoleProfileService service : services) {
            for (Role role : service.getSupportedRoles()) {
                serviceMap.put(role, service);
            }
        }
    }

    public Object getProfile(Role role, String userId) {
        RoleProfileService service = serviceMap.get(role);
        if (service == null) {
            throw new ResourceNotFoundException("No profile service found for role: " + role);
        }
        return service.getProfileByUserId(userId);
    }
}