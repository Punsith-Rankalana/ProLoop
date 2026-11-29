package com.jobplatform.service.impl;

import com.jobplatform.dto.request.ChangeRoleRequest;
import com.jobplatform.dto.response.AdminStatsResponse;
import com.jobplatform.dto.response.AdminUserResponse;
import com.jobplatform.dto.response.ListingResponse;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.mapper.ListingMapper;
import com.jobplatform.model.ListingStatus;
import com.jobplatform.model.User;
import com.jobplatform.repository.ExamRepository;
import com.jobplatform.repository.UserRepository;
import com.jobplatform.service.AdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminServiceImpl implements AdminService {

    private final UserRepository userRepository;
    private final ListingRepository listingRepository;
    private final ApplicationRepository applicationRepository;
    private final InterviewRepository interviewRepository;
    private final RatingRepository ratingRepository;
    private final ExamRepository examRepository;
    private final ListingMapper listingMapper;

    @Override
    public AdminStatsResponse getStats() {
        List<User> users = userRepository.findAll();
        return AdminStatsResponse.builder()
                .totalUsers(users.size())
                .totalStudents(users.stream().filter(u -> u.getRole().name().equals("STUDENT")).count())
                .totalFreelancers(users.stream().filter(u -> u.getRole().name().equals("FREELANCER")).count())
                .totalCompanies(users.stream().filter(u -> u.getRole().name().equals("COMPANY")).count())
                .totalListings(listingRepository.count())
                .openListings(listingRepository.findByStatus(ListingStatus.OPEN).size())
                .totalApplications(applicationRepository.count())
                .totalInterviews(interviewRepository.count())
                .totalRatings(ratingRepository.count())
                .totalExams(examRepository.count())
                .build();
    }

    @Override
    public List<AdminUserResponse> getAllUsers() {
        return userRepository.findAll().stream()
                .sorted((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()))
                .map(this::toUserResponse)
                .collect(Collectors.toList());
    }

    @Override
    public AdminUserResponse changeUserRole(String userId, ChangeRoleRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        user.setRole(request.getRole());
        userRepository.save(user);
        return toUserResponse(user);
    }

    @Override
    public void deleteUser(String userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        userRepository.delete(user);
    }

    @Override
    public List<ListingResponse> getAllListings() {
        return listingRepository.findAll().stream()
                .sorted((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()))
                .map(l -> listingMapper.toResponse(l, examRepository.findByListingId(l.getId()).isPresent()))
                .collect(Collectors.toList());
    }

    @Override
    public void deleteListing(String listingId) {
        if (!listingRepository.existsById(listingId)) {
            throw new ResourceNotFoundException("Listing not found: " + listingId);
        }
        listingRepository.deleteById(listingId);
    }

    private AdminUserResponse toUserResponse(User u) {
        return AdminUserResponse.builder()
                .id(u.getId())
                .name(u.getName())
                .email(u.getEmail())
                .role(u.getRole())
                .createdAt(u.getCreatedAt())
                .build();
    }
}