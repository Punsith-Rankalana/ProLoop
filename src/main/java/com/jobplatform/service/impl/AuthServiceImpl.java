package com.jobplatform.service.impl;

import com.jobplatform.dto.request.LoginRequest;
import com.jobplatform.dto.request.RegisterRequest;
import com.jobplatform.dto.response.AuthResponse;
import com.jobplatform.exception.DuplicateEmailException;
import com.jobplatform.mapper.UserMapper;
import com.jobplatform.model.CompanyProfile;
import com.jobplatform.model.Role;
import com.jobplatform.model.SeekerProfile;
import com.jobplatform.model.User;
import com.jobplatform.repository.CompanyProfileRepository;
import com.jobplatform.repository.SeekerProfileRepository;
import com.jobplatform.repository.UserRepository;
import com.jobplatform.security.JwtTokenProvider;
import com.jobplatform.security.UserPrincipal;
import com.jobplatform.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Collections;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final SeekerProfileRepository seekerProfileRepository;
    private final CompanyProfileRepository companyProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final AuthenticationManager authenticationManager;
    private final UserMapper userMapper;

    @Override
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new DuplicateEmailException("Email already in use: " + request.getEmail());
        }

        User user = User.builder()
                .name(request.getName())
                .email(request.getEmail())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .role(request.getRole())
                .build();

        userRepository.save(user);
        createEmptyProfile(user);

        UserPrincipal principal = UserPrincipal.from(user);
        String token = jwtTokenProvider.generateToken(principal);
        return userMapper.toAuthResponse(user, token);
    }

    @Override
    public AuthResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword())
        );

        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        String token = jwtTokenProvider.generateToken(principal);

        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new RuntimeException("User not found"));

        return userMapper.toAuthResponse(user, token);
    }

    private void createEmptyProfile(User user) {
        if (user.getRole() == Role.ADMIN) {
            return; // admins don't have a profile
        }
        if (user.getRole() == Role.COMPANY) {
            CompanyProfile profile = CompanyProfile.builder()
                    .userId(user.getId())
                    .build();
            companyProfileRepository.save(profile);
        } else {
            SeekerProfile profile = SeekerProfile.builder()
                    .userId(user.getId())
                    .skills(Collections.emptyList())
                    .experience(Collections.emptyList())
                    .projects(Collections.emptyList())
                    .preferredSectors(Collections.emptyList())
                    .build();
            seekerProfileRepository.save(profile);
        }
    }
}