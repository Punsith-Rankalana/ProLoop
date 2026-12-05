package com.jobplatform.ai;

import com.jobplatform.model.Listing;
import com.jobplatform.model.SeekerProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import com.jobplatform.skills.SkillRegistry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The one place a seeker is scored against a listing (0-100).
 *
 * Replaces the two duplicated copies that lived in MatchingServiceImpl and
 * ApplicationServiceImpl.
 *
 * Phase 1 (no semantic score):   skills 60 + sector 20 + experience 20
 * Phase 2 (semantic score given): skills 45 semantic + 15 keyword, sector 20, experience 20
 *
 * Weights come from AiProperties, so they can be tuned in application.yml.
 */
@Component
@RequiredArgsConstructor
public class MatchScorer {

    private final SkillNormalizer normalizer;
    private final AiProperties props;

    /**
     * @param score            total 0-100 (0 means "excluded", see score(...) below)
     * @param skillScore       points earned from skills
     * @param sectorScore      points earned from the sector preference
     * @param experienceScore  points earned from years of experience
     * @param matchedSkills    required skills the seeker has, in the listing's spelling
     * @param missingSkills    required skills the seeker lacks, in the listing's spelling
     */
    public record MatchResult(
            int score,
            int skillScore,
            int sectorScore,
            int experienceScore,
            List<String> matchedSkills,
            List<String> missingSkills) {
    }

    /** Keyword-only scoring (Phase 1 behaviour). */
    public MatchResult score(SeekerProfile seeker, Listing listing) {
        return score(seeker, listing, null);
    }

    /**
     * @param semanticSimilarity cosine similarity 0-1 from embeddings, or null if not available.
     *
     * When semanticSimilarity is null and the listing requires skills but the seeker has none of
     * them, the result is excluded (score 0, all points 0). This keeps the old behaviour.
     * When a semantic score is given, nobody is excluded here: the caller decides a similarity cut-off.
     */
    public MatchResult score(SeekerProfile seeker, Listing listing, Double semanticSimilarity) {
        List<String> matched = new ArrayList<>();
        List<String> missing = new ArrayList<>();

        // Skill ids are the source of truth; older documents without ids fall back to their skill names.
        Set<String> ownedIds = seeker.getSkillIds() != null
                ? new HashSet<>(seeker.getSkillIds())
                : new HashSet<>(SkillRegistry.idsOf(seeker.getSkills()));
        List<String> requiredIds = listing.getRequiredSkillIds() != null
                ? listing.getRequiredSkillIds()
                : SkillRegistry.idsOf(listing.getRequiredSkills());
        Map<String, String> labels = new HashMap<>();
        for (String name : listOrEmpty(listing.getRequiredSkills())) {
            labels.putIfAbsent(SkillRegistry.idFor(name), name);
        }
        for (String id : requiredIds) {
            String label = labels.getOrDefault(id, SkillRegistry.displayName(id));
            if (ownedIds.contains(id)) {
                matched.add(label);
            } else {
                missing.add(label);
            }
        }

        int considered = matched.size() + missing.size();
        double keywordRatio = considered == 0 ? 1.0 : (double) matched.size() / considered;

        // Old rule kept: required skills exist, none matched, no semantic score -> excluded.
        if (semanticSimilarity == null && considered > 0 && matched.isEmpty()) {
            return new MatchResult(0, 0, 0, 0, matched, missing);
        }

        int skillScore;
        if (semanticSimilarity == null) {
            skillScore = (int) Math.round(props.getSkillsPoints() * keywordRatio);
        } else {
            double similarity = Math.max(0.0, Math.min(1.0, semanticSimilarity));
            // A listing that names no required skills cannot be checked by keywords, so its keyword share
            // follows the semantic relevance instead of being handed out for free.
            double keywordShare = considered == 0 ? similarity : keywordRatio;
            skillScore = (int) Math.round(
                    props.getSemanticSkillsPoints() * similarity
                            + props.getKeywordSkillsPoints() * keywordShare);
        }

        boolean sectorMatch = listing.getSector() != null
                && seeker.getPreferredSectors() != null
                && seeker.getPreferredSectors().contains(listing.getSector());
        int sectorScore = sectorMatch ? props.getSectorPoints() : 0;

        boolean experienceMatch = seeker.getYearsOfExperience() >= listing.getRequiredExperienceYears();
        int experienceScore = experienceMatch ? props.getExperiencePoints() : 0;

        int total = Math.min(100, skillScore + sectorScore + experienceScore);
        return new MatchResult(total, skillScore, sectorScore, experienceScore, matched, missing);
    }

    private static List<String> listOrEmpty(List<String> list) {
        return list == null ? List.of() : list;
    }
}
