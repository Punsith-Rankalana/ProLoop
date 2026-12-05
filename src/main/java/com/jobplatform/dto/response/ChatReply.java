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
                        List<String> suggestedActions, boolean usedAi) {

    public record Filters(String sector, String employmentType, String workMode, String category) {
    }

    public record Selected(String id, String title, String companyName) {
    }
}
