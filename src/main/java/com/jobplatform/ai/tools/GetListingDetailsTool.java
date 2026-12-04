package com.jobplatform.ai.tools;

import com.jobplatform.ai.AgentTool;
import com.jobplatform.ai.ToolContext;
import com.jobplatform.ai.ToolSupport;
import com.jobplatform.model.Listing;
import com.jobplatform.model.ListingStatus;
import com.jobplatform.repository.ListingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class GetListingDetailsTool implements AgentTool {

    private final ListingRepository listingRepository;

    @Override
    public String name() {
        return "get_listing_details";
    }

    @Override
    public String description() {
        return "Returns the full description, requirements and qualifications of one open listing. "
                + "Use the id from an earlier search or recommendation result.";
    }

    @Override
    public Map<String, Object> parameters() {
        return ToolSupport.schema(
                Map.of("listing_id", ToolSupport.stringProp("The listing id from a previous tool result.")),
                "listing_id");
    }

    @Override
    public Object execute(ToolContext context, Map<String, Object> args) {
        String id = ToolSupport.stringArg(args, "listing_id");
        Listing listing = id.isEmpty() ? null : listingRepository.findById(id).orElse(null);
        if (listing == null || listing.getStatus() != ListingStatus.OPEN) {
            return Map.of("error", "That listing was not found or is no longer open. "
                    + "Use an id from a previous search result.");
        }

        context.show(new ToolContext.ListingRef(
                listing.getId(), listing.getTitle(), listing.getCompanyName(), null));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", listing.getId());
        out.put("title", ToolSupport.clip(listing.getTitle(), 120));
        out.put("company", ToolSupport.clip(listing.getCompanyName(), 80));
        out.put("track", listing.getSector() == null ? null : listing.getSector().name());
        out.put("description", ToolSupport.clip(listing.getDescription(), 1200));
        out.put("requiredSkills", listing.getRequiredSkills() == null ? List.of() : listing.getRequiredSkills());
        out.put("requiredYearsOfExperience", listing.getRequiredExperienceYears());
        out.put("qualifications", ToolSupport.clip(listing.getQualifications(), 500));
        return out;
    }
}
