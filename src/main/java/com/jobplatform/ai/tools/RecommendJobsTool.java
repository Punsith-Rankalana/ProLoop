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
public class RecommendJobsTool implements AgentTool {

    private final SeekerProfileRepository seekerProfileRepository;
    private final SemanticMatchService semanticMatchService;

    @Override
    public String name() {
        return "recommend_jobs";
    }

    @Override
    public String description() {
        return "Ranks open listings against the signed-in user's own saved profile (skills, experience, "
                + "preferred tracks). Use it for questions like 'what jobs fit me?'. Returns each listing's "
                + "match score, the skills the user already has and the ones they are missing.";
    }

    @Override
    public Map<String, Object> parameters() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("sector", ToolSupport.sectorProp());
        properties.put("limit", ToolSupport.intProp("How many listings to return, 1 to 8. Default 5."));
        return ToolSupport.schema(properties);
    }

    @Override
    public Object execute(ToolContext context, Map<String, Object> args) {
        SeekerProfile profile = seekerProfileRepository.findByUserId(context.userId()).orElse(null);
        if (profile == null) {
            return Map.of("error", "The user has no saved profile yet. Suggest they fill in their profile first.");
        }
        SemanticMatchService.Outcome outcome = semanticMatchService.recommend(
                profile, ToolSupport.sectorArg(args), ToolSupport.intArg(args, "limit", 5, 1, 8));
        return ToolSupport.listingsResult(outcome, context);
    }
}
