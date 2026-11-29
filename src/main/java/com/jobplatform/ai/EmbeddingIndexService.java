package com.jobplatform.ai;

import com.jobplatform.model.Listing;
import com.jobplatform.model.SeekerProfile;
import com.jobplatform.repository.ListingRepository;
import com.jobplatform.repository.SeekerProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Keeps the stored embeddings of listings and seeker profiles up to date.
 *
 * refresh(...) is called just before an entity is saved. It is best effort and never throws:
 * if Gemini is down or no key is set, the listing or profile still saves, just without a vector.
 * Run the admin reindex endpoint later to fill the gaps.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmbeddingIndexService {

    private static final int MAX_CONSECUTIVE_FAILURES = 3;

    private final EmbeddingService embeddings;
    private final EmbeddingTextBuilder texts;
    private final ListingRepository listingRepository;
    private final SeekerProfileRepository seekerProfileRepository;

    public record ReindexReport(
            int listingsUpdated, int listingsUnchanged, int listingsFailed,
            int seekersUpdated, int seekersUnchanged, int seekersFailed,
            boolean stoppedEarly) {
    }

    /** Sets the embedding on the entity in memory (caller saves). Returns true if it changed. */
    public boolean refresh(Listing listing) {
        try {
            return embedInto(listing, false);
        } catch (RuntimeException e) {
            log.warn("Could not embed listing: {}", e.getMessage());
            return false;
        }
    }

    /** Sets the embedding on the entity in memory (caller saves). Returns true if it changed. */
    public boolean refresh(SeekerProfile profile) {
        try {
            return embedInto(profile, false);
        } catch (RuntimeException e) {
            log.warn("Could not embed seeker profile: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Embeds every listing and seeker profile that is missing a vector or whose text changed.
     * With force=true everything is recomputed.
     *
     * @throws AiUnavailableException if no API key is configured
     */
    public ReindexReport reindexAll(boolean force) {
        if (!embeddings.isEnabled()) {
            throw new AiUnavailableException("GEMINI_API_KEY is not configured");
        }

        int listingsUpdated = 0, listingsUnchanged = 0, listingsFailed = 0;
        int seekersUpdated = 0, seekersUnchanged = 0, seekersFailed = 0;
        int consecutiveFailures = 0;
        boolean stoppedEarly = false;

        for (Listing listing : listingRepository.findAll()) {
            try {
                if (embedInto(listing, force)) {
                    listingRepository.save(listing);
                    listingsUpdated++;
                } else {
                    listingsUnchanged++;
                }
                consecutiveFailures = 0;
            } catch (AiUnavailableException e) {
                listingsFailed++;
                log.warn("Reindex of a listing failed: {}", e.getMessage());
                if (++consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                    stoppedEarly = true;
                    break;
                }
            }
        }

        if (!stoppedEarly) {
            for (SeekerProfile profile : seekerProfileRepository.findAll()) {
                try {
                    if (embedInto(profile, force)) {
                        seekerProfileRepository.save(profile);
                        seekersUpdated++;
                    } else {
                        seekersUnchanged++;
                    }
                    consecutiveFailures = 0;
                } catch (AiUnavailableException e) {
                    seekersFailed++;
                    log.warn("Reindex of a seeker profile failed: {}", e.getMessage());
                    if (++consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                        stoppedEarly = true;
                        break;
                    }
                }
            }
        }

        return new ReindexReport(listingsUpdated, listingsUnchanged, listingsFailed,
                seekersUpdated, seekersUnchanged, seekersFailed, stoppedEarly);
    }

    // ── internals ─────────────────────────────────────────────────────────────

    private boolean embedInto(Listing listing, boolean force) {
        if (!embeddings.isEnabled()) {
            return false;
        }
        String text = texts.forListing(listing);
        if (text.isBlank()) {
            return false;
        }
        String hash = texts.hash(modelKey(), text);
        if (!force && listing.getEmbedding() != null && hash.equals(listing.getEmbeddingHash())) {
            return false;
        }
        listing.setEmbedding(embeddings.embed(text));
        listing.setEmbeddingHash(hash);
        return true;
    }

    private boolean embedInto(SeekerProfile profile, boolean force) {
        if (!embeddings.isEnabled()) {
            return false;
        }
        String text = texts.forSeeker(profile);
        if (text.isBlank()) {
            return false;
        }
        String hash = texts.hash(modelKey(), text);
        if (!force && profile.getEmbedding() != null && hash.equals(profile.getEmbeddingHash())) {
            return false;
        }
        profile.setEmbedding(embeddings.embed(text));
        profile.setEmbeddingHash(hash);
        return true;
    }

    private String modelKey() {
        return embeddings.modelName() + ":" + embeddings.dimensions();
    }
}
