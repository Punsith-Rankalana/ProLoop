package com.jobplatform.dto.response;

import com.jobplatform.chat.FitAdvisor;
import com.jobplatform.matching.VacancySearchService;

import java.util.List;

/**
 * @param cards            vacancies to show, same card as the recommendations page (top match first)
 * @param fitReport        set for "check my fit" and "what should I improve"
 * @param filters          the filters now in force, so the UI can show and remove them
 * @param needsSelection   true when a vacancy must be chosen first; cards then offer choices
 * @param usedAi           true when one AI call was needed to understand the message
 */
public record ChatReply(String sessionId, String reply, List<VacancySearchService.Card> cards,
                        FitAdvisor.FitReport fitReport, Filters filters, Selected selected, boolean needsSelection,
                        List<String> suggestedActions, boolean usedAi, Evidence evidence) {

    /**
     * Where the fit comparison got its evidence.
     *
     * @param source            PROFILE or CV
     * @param label             for example "CV version 2 (uploaded file qa-cv.pdf)" or "your profile"
     * @param status            READY, PENDING (still being read) or UNREADABLE
     * @param offerProfileCheck true when the chosen CV cannot be used yet. The chat does NOT switch by itself: the seeker may
     *                          choose a profile-based check
     */
    public record Evidence(String source, String label, String status, boolean offerProfileCheck, String cvVersionId) {
    }

    public record Filters(String sector, String employmentType, String workMode, String category) {
    }

    public record Selected(String id, String title, String companyName) {
    }
}
