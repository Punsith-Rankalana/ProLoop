package com.jobplatform.ai;

import com.jobplatform.model.Listing;
import com.jobplatform.model.ListingStatus;
import com.jobplatform.model.SeekerProfile;
import com.jobplatform.repository.ListingRepository;
import com.jobplatform.repository.SeekerProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Keeps the stored embeddings of listings and seeker profiles up to date.
 *
 * refresh(...) can be called for ONE entity on demand. It is no longer called when a listing or profile is saved, so
 * saving never waits on or pays for an AI request. The admin reindex endpoint fills vectors in small, capped batches.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmbeddingIndexService {

    private static final int MAX_CONSECUTIVE_FAILURES = 3;
    private static final int PAGE_SIZE = 25;
    /** Smallest possible ObjectId as text. "Greater than" this reaches every document. */
    private static final String FIRST_ID = "000000000000000000000000";

    private final EmbeddingService embeddings;
    private final EmbeddingTextBuilder texts;
    private final ListingRepository listingRepository;
    private final SeekerProfileRepository seekerProfileRepository;
    private final AiProperties props;

    /** @param embedded items given a vector in this run */
    public record BatchReport(int embedded, int failed, boolean budgetExhausted, boolean stoppedEarly, int budget) {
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
     * Embeds at most min(requested, app.ai.reindex-max-items-per-run) items that have no vector yet: open listings
     * first, then seeker profiles, a page at a time in id order. Changed items are not re-embedded here. Stops after
     * repeated failures. Not used by normal saving, searching or chatting.
     *
     * @throws AiUnavailableException if bulk reindexing is disabled or no API key is configured
     */
    public BatchReport reindexBatch(int requested) {
        if (!props.isBulkReindexEnabled()) {
            throw new AiUnavailableException("Bulk reindexing is disabled (app.ai.bulk-reindex-enabled=false)");
        }
        if (!embeddings.isEnabled()) {
            throw new AiUnavailableException("GEMINI_API_KEY is not configured");
        }
        int budget = Math.max(1, Math.min(requested, props.getReindexMaxItemsPerRun()));
        int embedded = 0;
        int failed = 0;
        int consecutiveFailures = 0;
        boolean stoppedEarly = false;

        String after = FIRST_ID;
        while (embedded + failed < budget && !stoppedEarly) {
            int pageSize = Math.min(PAGE_SIZE, budget - embedded - failed);
            List<Listing> page = listingRepository.findByStatusAndEmbeddingHashIsNullAndIdGreaterThan(
                    ListingStatus.OPEN, after, PageRequest.of(0, pageSize, Sort.by("id"))).getContent();
            if (page.isEmpty()) break;
            for (Listing listing : page) {
                after = listing.getId();
                try {
                    if (embedInto(listing, false)) {
                        listingRepository.save(listing);
                        embedded++;
                    }
                    consecutiveFailures = 0;
                } catch (AiUnavailableException e) {
                    failed++;
                    log.warn("Reindex of a listing failed: {}", e.getMessage());
                    if (++consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                        stoppedEarly = true;
                        break;
                    }
                }
            }
        }

        after = FIRST_ID;
        while (embedded + failed < budget && !stoppedEarly) {
            int pageSize = Math.min(PAGE_SIZE, budget - embedded - failed);
            List<SeekerProfile> page = seekerProfileRepository.findByEmbeddingHashIsNullAndIdGreaterThan(
                    after, PageRequest.of(0, pageSize, Sort.by("id"))).getContent();
            if (page.isEmpty()) break;
            for (SeekerProfile profile : page) {
                after = profile.getId();
                try {
                    if (embedInto(profile, false)) {
                        seekerProfileRepository.save(profile);
                        embedded++;
                    }
                    consecutiveFailures = 0;
                } catch (AiUnavailableException e) {
                    failed++;
                    log.warn("Reindex of a seeker profile failed: {}", e.getMessage());
                    if (++consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                        stoppedEarly = true;
                        break;
                    }
                }
            }
        }
        return new BatchReport(embedded, failed, embedded + failed >= budget, stoppedEarly, budget);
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
