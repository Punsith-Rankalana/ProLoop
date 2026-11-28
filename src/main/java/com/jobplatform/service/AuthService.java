package com.jobplatform.service;

import com.jobplatform.dto.request.LoginRequest;
import com.jobplatform.dto.request.RegisterRequest;
import com.jobplatform.dto.response.AuthResponse;

public interface AuthService {
    AuthResponse register(RegisterRequest request);
    AuthResponse login(LoginRequest request);
}
