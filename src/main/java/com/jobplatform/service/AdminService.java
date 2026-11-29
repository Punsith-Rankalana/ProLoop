package com.jobplatform.service;

import com.jobplatform.dto.request.ChangeRoleRequest;
import com.jobplatform.dto.response.AdminStatsResponse;
import com.jobplatform.dto.response.AdminUserResponse;
import com.jobplatform.dto.response.ListingResponse;

import java.util.List;

public interface AdminService {

    AdminStatsResponse getStats();

    List<AdminUserResponse> getAllUsers();

    AdminUserResponse changeUserRole(String userId, ChangeRoleRequest request);

    void deleteUser(String userId);

    List<ListingResponse> getAllListings();

    void deleteListing(String listingId);
}