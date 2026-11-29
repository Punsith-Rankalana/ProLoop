package com.jobplatform.ai.tools;

import com.jobplatform.ai.AgentTool;
import com.jobplatform.ai.SemanticMatchService;
import com.jobplatform.ai.ToolContext;
import com.jobplatform.ai.ToolSupport;
import com.jobplatform.model.SeekerProfile;
import com.jobplatform.repository.SeekerProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class SearchListingsTool implements AgentTool {

    private final SeekerProfileRepository seekerProfileRepository;
    private final SemanticMatchService semanticMatchService;

    @Override
    public String name() {
        return "search_listings";
    }

    @Override
    public String description() {
        return "Searches open listings by meaning for a free-text request such as 'react and node, 2 years "
                + "experience' or 'data internship'. Use it when the user asks about particular skills or "
                + "topics instead of 'what fits me'. Returns match scores and matched and missing skills.";
    }

    @Override
    public Map<String, Object> parameters() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("query", ToolSupport.stringProp(
                "What to look for: skills, topics and years of experience, in plain words."));
        properties.put("sector", ToolSupport.sectorProp());
        properties.put("limit", ToolSupport.intProp("How many listings to return, 1 to 8. Default 5."));
        return ToolSupport.schema(properties, "query");
    }

    @Override
    public Object execute(ToolContext context, Map<String, Object> args) {
        String query = ToolSupport.clip(ToolSupport.stringArg(args, "query"), 500);
        if (query.length() < 2) {
            return Map.of("error", "A search query is required.");
        }
        SeekerProfile profile = seekerProfileRepository.findByUserId(context.userId()).orElse(null);
        SemanticMatchService.Outcome outcome = semanticMatchService.search(
                query, profile, ToolSupport.sectorArg(args), ToolSupport.intArg(args, "limit", 5, 1, 8));
        return ToolSupport.listingsResult(outcome, context);
    }
}
