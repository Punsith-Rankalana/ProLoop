package com.jobplatform.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AdminStatsResponse {
    private long totalUsers;
    private long totalStudents;
    private long totalFreelancers;
    private long totalCompanies;
    private long totalListings;
    private long openListings;
    private long totalApplications;
    private long totalInterviews;
    private long totalRatings;
    private long totalExams;
}