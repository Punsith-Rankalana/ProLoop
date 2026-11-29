package com.jobplatform.ai;

import com.jobplatform.model.Experience;
import com.jobplatform.model.Listing;
import com.jobplatform.model.Project;
import com.jobplatform.model.SeekerProfile;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * Builds the text that gets embedded, and a hash of it.
 *
 * The hash lets us skip the API call when nothing relevant changed
 * (for example when a seeker only edits their GitHub link).
 */
@Component
public class EmbeddingTextBuilder {

    private static final int MAX_FIELD_CHARS = 400;
    private static final int MAX_TOTAL_CHARS = 6000;

    public String forListing(Listing listing) {
        StringBuilder sb = new StringBuilder();
        line(sb, "Job listing", listing.getTitle());
        line(sb, "Track", listing.getSector() == null ? null : listing.getSector().name());
        line(sb, "Required skills", joinSkills(listing.getRequiredSkills()));
        if (listing.getRequiredExperienceYears() > 0) {
            line(sb, "Minimum experience", listing.getRequiredExperienceYears() + " years");
        }
        line(sb, "Description", listing.getDescription());
        line(sb, "Qualifications", listing.getQualifications());
        return cap(sb);
    }

    /** Empty string if the profile has nothing worth embedding yet. */
    public String forSeeker(SeekerProfile profile) {
        StringBuilder sb = new StringBuilder();
        line(sb, "Skills", joinSkills(profile.getSkills()));
        if (profile.getYearsOfExperience() > 0) {
            line(sb, "Experience", profile.getYearsOfExperience() + " years");
        }

        if (profile.getExperience() != null) {
            List<String> jobs = new ArrayList<>();
            for (Experience e : profile.getExperience()) {
                if (e == null) {
                    continue;
                }
                String entry = describe(joinNonBlank(" at ", e.getRole(), e.getOrganization()), e.getDescription());
                if (!entry.isBlank()) {
                    jobs.add(entry);
                }
            }
            line(sb, "Work history", String.join("; ", jobs));
        }

        if (profile.getProjects() != null) {
            List<String> projects = new ArrayList<>();
            for (Project p : profile.getProjects()) {
                if (p == null) {
                    continue;
                }
                String entry = describe(p.getTitle(), p.getDescription());
                if (!entry.isBlank()) {
                    projects.add(entry);
                }
            }
            line(sb, "Projects", String.join("; ", projects));
        }

        if (profile.getPreferredSectors() != null && !profile.getPreferredSectors().isEmpty()) {
            List<String> sectors = new ArrayList<>();
            profile.getPreferredSectors().forEach(s -> sectors.add(s.name()));
            line(sb, "Interested in", String.join(", ", sectors));
        }

        if (sb.length() == 0) {
            return "";
        }
        return cap(new StringBuilder("Candidate profile\n").append(sb));
    }

    /** SHA-256 of "modelKey + text". Changing the model or dimensions changes the hash, so everything re-embeds. */
    public String hash(String modelKey, String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest((modelKey + "\n" + text).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private static void line(StringBuilder sb, String label, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        sb.append(label).append(": ").append(clip(value.trim())).append('\n');
    }

    private static String joinSkills(List<String> skills) {
        if (skills == null) {
            return "";
        }
        List<String> clean = new ArrayList<>();
        for (String s : skills) {
            if (s != null && !s.isBlank()) {
                clean.add(s.trim());
            }
        }
        return String.join(", ", clean);
    }

    private static String joinNonBlank(String delimiter, String... parts) {
        List<String> clean = new ArrayList<>();
        for (String part : parts) {
            if (part != null && !part.isBlank()) {
                clean.add(part.trim());
            }
        }
        return String.join(delimiter, clean);
    }

    private static String describe(String heading, String description) {
        String head = heading == null ? "" : heading.trim();
        String desc = description == null ? "" : clip(description.trim());
        if (head.isEmpty()) {
            return desc;
        }
        return desc.isEmpty() ? head : head + ": " + desc;
    }

    private static String clip(String text) {
        return text.length() <= MAX_FIELD_CHARS ? text : text.substring(0, MAX_FIELD_CHARS);
    }

    private static String cap(StringBuilder sb) {
        String text = sb.toString().trim();
        return text.length() <= MAX_TOTAL_CHARS ? text : text.substring(0, MAX_TOTAL_CHARS);
    }
}
