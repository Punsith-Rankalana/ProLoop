package com.jobplatform.dto.response;

import com.jobplatform.model.Sector;

import java.util.List;

/**
 * @param mode "semantic" (embeddings used) or "keyword" (fallback)
 */
public record SmartSearchResponse(String mode, int count, List<Item> results) {

    /**
     * @param matchScore 0-100, same scale as the existing auto-match score
     * @param similarity raw cosine similarity for tuning, null in keyword mode
     */
    public record Item(
            String listingId,
            String title,
            String companyName,
            Sector sector,
            List<String> requiredSkills,
            int requiredExperienceYears,
            int matchScore,
            Double similarity,
            List<String> matchedSkills,
            List<String> missingSkills) {
    }
}
