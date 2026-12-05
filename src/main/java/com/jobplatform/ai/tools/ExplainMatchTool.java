package com.jobplatform.ai.tools;

import com.jobplatform.ai.AgentTool;
import com.jobplatform.ai.SemanticMatchService;
import com.jobplatform.ai.ToolContext;
import com.jobplatform.ai.ToolSupport;
import com.jobplatform.model.Listing;
import com.jobplatform.model.ListingStatus;
import com.jobplatform.model.SeekerProfile;
import com.jobplatform.repository.ListingRepository;
import com.jobplatform.repository.SeekerProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class ExplainMatchTool implements AgentTool {

    private final SeekerProfileRepository seekerProfileRepository;
    private final ListingRepository listingRepository;
    private final SemanticMatchService semanticMatchService;

    @Override
    public String name() {
        return "explain_match";
    }

    @Override
    public String description() {
        return "Explains how well the signed-in user fits one listing: score breakdown, the required skills "
                + "they have and lack, and any gap in years of experience. Use it for 'why does this fit' or "
                + "'what am I missing for this job'.";
    }

    @Override
    public Map<String, Object> parameters() {
        return ToolSupport.schema(
                Map.of("listing_id", ToolSupport.stringProp("The listing id from a previous tool result.")),
                "listing_id");
    }

    @Override
    public Object execute(ToolContext context, Map<String, Object> args) {
        SeekerProfile profile = seekerProfileRepository.findByUserId(context.userId()).orElse(null);
        if (profile == null) {
            return Map.of("error", "The user has no saved profile yet. Suggest they fill in their profile first.");
        }
        String id = ToolSupport.stringArg(args, "listing_id");
        Listing listing = id.isEmpty() ? null : listingRepository.findById(id).orElse(null);
        if (listing == null || listing.getStatus() != ListingStatus.OPEN) {
            return Map.of("error", "That listing was not found or is no longer open. "
                    + "Use an id from a previous search result.");
        }

        SemanticMatchService.Explanation explanation = semanticMatchService.explain(profile, listing);
        var match = explanation.match();

        context.show(new ToolContext.ListingRef(
                listing.getId(), listing.getTitle(), listing.getCompanyName(), match.score()));

        int gap = Math.max(0, listing.getRequiredExperienceYears() - profile.getYearsOfExperience());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("listingId", listing.getId());
        out.put("title", ToolSupport.clip(listing.getTitle(), 120));
        out.put("company", ToolSupport.clip(listing.getCompanyName(), 80));
        out.put("matchScore", match.score());
        out.put("skillPoints", match.skillScore());
        out.put("sectorPoints", match.sectorScore());
        out.put("experiencePoints", match.experienceScore());
        out.put("matchedSkills", match.matchedSkills());
        out.put("missingSkills", match.missingSkills());
        out.put("yourYearsOfExperience", profile.getYearsOfExperience());
        out.put("requiredYearsOfExperience", listing.getRequiredExperienceYears());
        out.put("experienceGapYears", gap);
        out.put("trackIsPreferred", match.sectorScore() > 0);
        out.put("analysis", explanation.mode());
        if (explanation.relevance() != null) {
            out.put("topicRelevancePercent", (int) Math.round(explanation.relevance() * 100));
        }
        if (match.score() == 0 && !match.missingSkills().isEmpty() && match.matchedSkills().isEmpty()
                && explanation.relevance() == null) {
            out.put("note", "None of the required skills matched, so this listing is not a fit right now.");
        }
        return out;
    }
}
