package com.jobplatform.listing;

import com.jobplatform.model.EmploymentType;
import com.jobplatform.model.JobCategory;
import com.jobplatform.model.WorkMode;
import com.jobplatform.skills.RoleRegistry;
import com.jobplatform.skills.SkillRegistry;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;

/** Derives the indexed, matching-ready fields of a listing from what the recruiter entered. Pure, no AI. */
public final class ListingStructurer {

    /** Bump when the extraction prompt or the validation rules change; cached extractions then refresh. */
    public static final int EXTRACTION_SCHEMA_VERSION = 1;

    /** Stored as openUntil when a listing has no deadline, so one indexed range query covers "not expired". */
    public static final Instant NO_DEADLINE = Instant.parse("9999-12-31T00:00:00Z");

    private ListingStructurer() {
    }

    /** @param preferredSkillIds never overlaps requiredSkillIds */
    public record Structure(List<String> requiredSkillIds, List<String> preferredSkillIds, List<String> roleFamilyIds) {
    }

    public record Inferred(JobCategory category, EmploymentType employmentType, WorkMode workMode, Structure structure) {
    }

    public static Structure structure(String title, String experienceRole, List<String> required, List<String> preferred) {
        List<String> requiredIds = SkillRegistry.idsOf(required);
        List<String> preferredIds = new ArrayList<>(SkillRegistry.idsOf(preferred));
        preferredIds.removeAll(requiredIds);

        LinkedHashSet<String> roles = new LinkedHashSet<>(RoleRegistry.familiesFor(title));
        roles.addAll(RoleRegistry.familiesFor(experienceRole));
        return new Structure(requiredIds, preferredIds, new ArrayList<>(roles));
    }

    /**
     * Safe suggestions for older listings: only what the existing title, description and skills clearly say. Anything
     * ambiguous stays null. No AI is used.
     */
    public static Inferred inferLegacy(String title, String description, List<String> required) {
        Structure structure = structure(title, null, required, List.of());
        String text = " " + SkillRegistry.words((title == null ? "" : title) + " " + (description == null ? "" : description)) + " ";

        WorkMode mode = null;
        boolean hybrid = text.contains(" hybrid ");
        boolean onSite = text.contains(" on site ") || text.contains(" onsite ") || text.contains(" in office ")
                || text.contains(" office based ");
        boolean remote = text.contains(" remote ") || text.contains(" work from home ") || text.contains(" wfh ");
        if (hybrid) mode = WorkMode.HYBRID;
        else if (remote && !onSite) mode = WorkMode.REMOTE;
        else if (onSite && !remote) mode = WorkMode.ON_SITE;

        EmploymentType type = null;
        boolean part = text.contains(" part time ");
        boolean full = text.contains(" full time ");
        if (part && !full) type = EmploymentType.PART_TIME;
        else if (full && !part) type = EmploymentType.FULL_TIME;

        return new Inferred(RoleRegistry.categoryFor(structure.roleFamilyIds()), type, mode, structure);
    }

    /** SHA-256 hex of the parts. Same parts, same fingerprint. */
    public static String fingerprint(String... parts) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (String p : parts) {
                md.update((p == null ? "" : p).getBytes(StandardCharsets.UTF_8));
                md.update((byte) 0x1F);
            }
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Whitespace and case do not count as a change to the description. */
    public static String normaliseText(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
