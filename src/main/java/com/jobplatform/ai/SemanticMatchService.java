package com.jobplatform.ai;

import com.jobplatform.matching.MatchingProperties;
import com.jobplatform.matching.SearchFilters;
import com.jobplatform.matching.VacancyRetriever;
import com.jobplatform.model.Listing;
import com.jobplatform.skills.SkillRegistry;
import com.jobplatform.model.ListingStatus;
import com.jobplatform.model.Sector;
import com.jobplatform.model.SeekerProfile;
import com.jobplatform.repository.ListingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Ranks open listings by meaning, not only by exact words.
 *
 * Two entry points:
 *  - search(query, ...)      free text such as "python and sql, 1 year experience"
 *  - recommend(seeker, ...)  the logged-in seeker's own profile against all listings
 *
 * If embeddings are unavailable (no key, Gemini down, vectors not built yet) both fall back to
 * keyword matching and report mode "keyword" so the caller can tell.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SemanticMatchService {

    private static final int QUERY_CACHE_SIZE = 200;

    private final ListingRepository listingRepository;
    private final EmbeddingService embeddings;
    private final MatchScorer scorer;
    private final QueryTextAnalyzer analyzer;
    private final AiProperties props;
    private final VacancyRetriever retriever;
    private final MatchingProperties matchingProps;

    /** Remembers recent query vectors so repeated searches cost nothing. */
    private final Map<String, double[]> queryCache = Collections.synchronizedMap(
            new LinkedHashMap<String, double[]>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, double[]> eldest) {
                    return size() > QUERY_CACHE_SIZE;
                }
            });

    /** @param similarity raw cosine similarity (for tuning), or null in keyword mode */
    public record RankedListing(Listing listing, MatchScorer.MatchResult match, Double similarity) {
    }

    /** @param mode "semantic" or "keyword" */
    public record Outcome(String mode, List<RankedListing> results) {
    }

    /**
     * How one seeker fits one listing.
     *
     * @param relevance topic relevance 0..1 from embeddings, or null in keyword mode
     */
    public record Explanation(MatchScorer.MatchResult match, Double relevance, String mode) {
    }

    /**
     * @param seeker the caller's profile, or null. Supplies preferred sectors, and years of experience
     *               when the query does not state any.
     */
    public Outcome search(String query, SeekerProfile seeker, Sector sector, int limit) {
        List<Listing> listings = boundedListings(sector, seeker, query);

        int years = analyzer.extractYears(query)
                .orElse(seeker == null ? 0 : seeker.getYearsOfExperience());
        List<Sector> sectors = (seeker == null || seeker.getPreferredSectors() == null)
                ? List.of() : seeker.getPreferredSectors();
        List<String> phrases = analyzer.phrases(query);

        double[] queryVector = embedQuery(query);
        String mode = queryVector == null ? "keyword" : "semantic";

        List<RankedListing> ranked = new ArrayList<>();
        for (Listing listing : listings) {
            List<String> mentioned = analyzer.skillsMentioned(phrases, listing.getRequiredSkills());
            SeekerProfile standIn = SeekerProfile.builder()
                    .skills(mentioned)
                    .yearsOfExperience(years)
                    .preferredSectors(sectors)
                    .build();
            Double raw = queryVector == null ? null : rawSimilarity(queryVector, listing.getEmbedding());
            consider(ranked, listing, standIn, raw);
        }
        return finish(mode, ranked, limit);
    }

    /** The seeker's saved profile against every open listing. */
    public Outcome recommend(SeekerProfile seeker, Sector sector, int limit) {
        List<Listing> listings = boundedListings(sector, seeker, null);
        boolean semantic = embeddings.isEnabled() && seeker.getEmbedding() != null;

        List<RankedListing> ranked = new ArrayList<>();
        for (Listing listing : listings) {
            Double raw = semantic ? rawSimilarity(seeker.getEmbedding(), listing.getEmbedding()) : null;
            consider(ranked, listing, seeker, raw);
        }
        return finish(semantic ? "semantic" : "keyword", ranked, limit);
    }

    /** Score breakdown for one seeker and one listing, used by the chat agent's explain_match tool. */
    public Explanation explain(SeekerProfile seeker, Listing listing) {
        boolean semantic = embeddings.isEnabled() && seeker.getEmbedding() != null && listing.getEmbedding() != null;
        Double raw = semantic ? rawSimilarity(seeker.getEmbedding(), listing.getEmbedding()) : null;
        Double relevance = raw == null ? null : rescale(raw, props.getSemanticFloor(), props.getSemanticCeiling());
        MatchScorer.MatchResult match = scorer.score(seeker, listing, relevance);
        return new Explanation(match, relevance, relevance == null ? "keyword" : "semantic");
    }

    // ── internals ─────────────────────────────────────────────────────────────

    private void consider(List<RankedListing> out, Listing listing, SeekerProfile who, Double rawSimilarity) {
        Double scaled = rawSimilarity == null
                ? null
                : rescale(rawSimilarity, props.getSemanticFloor(), props.getSemanticCeiling());
        MatchScorer.MatchResult match = scorer.score(who, listing, scaled);

        boolean relevant = !match.matchedSkills().isEmpty() || (scaled != null && scaled > 0);
        if (relevant && match.score() > 0) {
            out.add(new RankedListing(listing, match, rawSimilarity));
        }
    }

    private Outcome finish(String mode, List<RankedListing> ranked, int limit) {
        ranked.sort((a, b) -> {
            int byScore = Integer.compare(b.match().score(), a.match().score());
            if (byScore != 0) {
                return byScore;
            }
            return Double.compare(similarityOrLow(b), similarityOrLow(a));
        });
        List<RankedListing> top = ranked.size() > limit ? new ArrayList<>(ranked.subList(0, limit)) : ranked;
        return new Outcome(mode, top);
    }

    private static double similarityOrLow(RankedListing r) {
        return r.similarity() == null ? -1.0 : r.similarity();
    }

    /**
     * Semantic ranking only ever sees a bounded shortlist from indexed lookups (never every open listing). Vectors are
     * loaded for those few documents only.
     */
    private List<Listing> boundedListings(Sector sector, SeekerProfile seeker, String queryText) {
        List<String> skillIds = seeker == null ? List.of()
                : (seeker.getSkillIds() != null ? seeker.getSkillIds() : SkillRegistry.idsOf(seeker.getSkills()));
        return retriever.shortlist(new VacancyRetriever.Request(skillIds, List.of(), queryText,
                new SearchFilters(sector, null, null, null), null, true, matchingProps.getShortlistSize()));
    }

    private double[] embedQuery(String query) {
        if (!embeddings.isEnabled()) {
            return null;
        }
        String clean = query.trim();
        String key = clean.toLowerCase(Locale.ROOT);
        double[] cached = queryCache.get(key);
        if (cached != null) {
            return cached;
        }
        try {
            double[] vector = embeddings.embed(clean);
            queryCache.put(key, vector);
            return vector;
        } catch (AiUnavailableException e) {
            log.warn("Semantic search unavailable, using keyword matching: {}", e.getMessage());
            return null;
        }
    }

    private static Double rawSimilarity(double[] a, double[] b) {
        if (a == null || b == null || a.length != b.length) {
            return null;
        }
        return VectorMath.cosine(a, b);
    }

    /** Maps raw cosine similarity onto 0..1 using the configured floor and ceiling. */
    static double rescale(double raw, double floor, double ceiling) {
        if (ceiling <= floor) {
            return raw >= ceiling ? 1.0 : 0.0;
        }
        return Math.max(0.0, Math.min(1.0, (raw - floor) / (ceiling - floor)));
    }
}
