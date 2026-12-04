package com.jobplatform.ai.tools;

import com.jobplatform.ai.AgentTool;
import com.jobplatform.ai.ToolContext;
import com.jobplatform.ai.ToolSupport;
import com.jobplatform.model.Experience;
import com.jobplatform.model.Project;
import com.jobplatform.model.SeekerProfile;
import com.jobplatform.repository.SeekerProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class GetMyProfileTool implements AgentTool {

    private final SeekerProfileRepository seekerProfileRepository;

    @Override
    public String name() {
        return "get_my_profile";
    }

    @Override
    public String description() {
        return "Returns the signed-in user's saved profile: skills, years of experience, preferred tracks, "
                + "work history and projects. Call it when you need to know what the user can do.";
    }

    @Override
    public Map<String, Object> parameters() {
        return Map.of();
    }

    @Override
    public Object execute(ToolContext context, Map<String, Object> args) {
        SeekerProfile profile = seekerProfileRepository.findByUserId(context.userId()).orElse(null);
        if (profile == null) {
            return Map.of("error", "The user has no saved profile yet. Suggest they fill in their profile first.");
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("skills", profile.getSkills() == null ? List.of() : profile.getSkills());
        out.put("yearsOfExperience", profile.getYearsOfExperience());

        List<String> tracks = new ArrayList<>();
        if (profile.getPreferredSectors() != null) {
            profile.getPreferredSectors().forEach(s -> tracks.add(s.name()));
        }
        out.put("preferredTracks", tracks);

        List<Map<String, Object>> work = new ArrayList<>();
        if (profile.getExperience() != null) {
            for (Experience e : profile.getExperience()) {
                if (e == null) {
                    continue;
                }
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("role", ToolSupport.clip(e.getRole(), 100));
                item.put("organization", ToolSupport.clip(e.getOrganization(), 100));
                item.put("duration", ToolSupport.clip(e.getDuration(), 60));
                item.put("description", ToolSupport.clip(e.getDescription(), 300));
                work.add(item);
            }
        }
        out.put("workHistory", work);

        List<Map<String, Object>> projects = new ArrayList<>();
        if (profile.getProjects() != null) {
            for (Project p : profile.getProjects()) {
                if (p == null) {
                    continue;
                }
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("title", ToolSupport.clip(p.getTitle(), 100));
                item.put("description", ToolSupport.clip(p.getDescription(), 300));
                projects.add(item);
            }
        }
        out.put("projects", projects);
        out.put("hasCvUploaded", profile.getCvUrl() != null && !profile.getCvUrl().isBlank());
        return out;
    }
}
