package com.jobplatform.dto.response;

import com.jobplatform.model.GenerationParams;

import java.time.Instant;
import java.util.List;

/**
 * Recruiter view of a draft, with answer keys and rubrics.
 *
 * @param reused        true when an earlier draft for the same request was returned and no new AI call was made
 * @param approvedExamId set once approved: the immutable exam version candidates will be given
 * @param problems      what must be fixed before approval (empty when ready)
 */
public record ExamDraftResponse(String id, String listingId, String title, int timeLimitMinutes,
                                List<QuestionWithAnswerResponse> questions, GenerationParams params, String source,
                                List<String> notes, List<String> problems, String approvedExamId, Integer approvedExamVersion,
                                boolean reused, Instant updatedAt) {
}
