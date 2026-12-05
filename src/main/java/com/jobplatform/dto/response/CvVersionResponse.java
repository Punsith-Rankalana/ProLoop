package com.jobplatform.dto.response;

import com.jobplatform.model.CvContent;

import java.time.Instant;
import java.util.List;

/**
 * @param extractionStatus PENDING, RUNNING, READY, UNREADABLE or FAILED
 * @param content          what was read from the CV; only in the detail view
 */
public record CvVersionResponse(String id, int version, String source, String label, String originalName, Instant createdAt,
                                String extractionStatus, boolean readable, boolean enriched, List<String> uncertainFields,
                                CvContent content) {
}
