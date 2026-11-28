package com.jobplatform.service;

public interface ProfileService<R, S> {
    R createOrUpdateProfile(String userId, S request);
    R getProfile(String userId);
}