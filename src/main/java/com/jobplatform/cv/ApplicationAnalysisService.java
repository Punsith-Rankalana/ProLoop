package com.jobplatform.cv;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobplatform.dto.response.EvidenceResponse;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.matching.MatchInputs;
import com.jobplatform.matching.MatchingProperties;
import com.jobplatform.matching.VacancySearchService;
import com.jobplatform.model.*;
import com.jobplatform.repository.*;
import com.jobplatform.skills.SkillRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Compares each application's SUBMITTED CV version with the vacancy's CURRENT criteria and saves the result by
 * (application, CV version, criteria version, scoring version). The same work is never repeated: an existing result is
 * reused. When criteria change, affected scores are marked PENDING_REFRESH at once and recalculated in the background,
 * so scores from different criteria are never shown as directly comparable. No AI is used here.
 */
@Slf4j
@Service
public class ApplicationAnalysisService {

    private static final int BATCH = 100;

    private final ApplicationRepository applications;
    private final ListingRepository listings;
    private final CvVersionRepository versions;
    private final CvExtractionRepository extractions;
    private final ApplicationAnalysisRepository analyses;
    private final MatchingProperties props;
    private final MongoTemplate mongo;
    private final ObjectMapper mapper;
    private final TaskExecutor executor;

    public ApplicationAnalysisService(ApplicationRepository applications, ListingRepository listings, CvVersionRepository versions,
                                      CvExtractionRepository extractions, ApplicationAnalysisRepository analyses,
                                      MatchingProperties props, MongoTemplate mongo, ObjectMapper mapper,
                                      @Qualifier("cvTaskExecutor") TaskExecutor executor) {
        this.applications = applications;
        this.listings = listings;
        this.versions = versions;
        this.extractions = extractions;
        this.analyses = analyses;
        this.props = props;
        this.mongo = mongo;
        this.mapper = mapper;
        this.executor = executor;
    }

    /** Idempotent. Never throws to the caller: an application must not fail because analysis did. */
    public void analyse(Application app) {
        try {
            doAnalyse(app);
        } catch (RuntimeException e) {
            log.warn("Analysis of an application failed: {}", e.getClass().getSimpleName());
        }
    }

    private void doAnalyse(Application app) {
        if (app.getCvVersionId() == null) return; // legacy application: keeps its profile-based score
        Listing listing = listings.findById(app.getListingId()).orElse(null);
        CvVersion version = versions.findById(app.getCvVersionId()).orElse(null);
        if (listing == null || version == null) return;

        CvExtraction ex = extractions.findByCvVersionId(version.getId()).orElse(null);
        if (ex == null || CvExtraction.PENDING.equals(ex.getStatus()) || CvExtraction.RUNNING.equals(ex.getStatus())) {
            setScore(app.getId(), listing.getId(), null, null, ScoreStatus.PENDING_CV, listing.getCriteriaVersion());
            return;
        }

        int criteria = listing.getCriteriaVersion();
        int scoring = AnalysisBuilder.SCORING_VERSION;
        ApplicationAnalysis row = analyses.findByApplicationIdAndCvVersionIdAndCriteriaVersionAndScoringVersion(
                app.getId(), version.getId(), criteria, scoring).orElse(null);

        AnalysisBuilder.Result result;
        if (row != null) {
            result = read(row.getResultJson()); // same work done before: reuse it
        } else {
            CvContent content = ex.getContent() == null ? new CvContent() : ex.getContent();
            MatchInputs.Candidate candidate = CvEvidence.candidateOf(content);
            result = AnalysisBuilder.build(candidate, VacancySearchService.vacancyOf(listing), props.weights(),
                    YearMonth.now(ZoneOffset.UTC), content.getExcerpts(), new AnalysisBuilder.Quality(ex.isReadable(), ex.isEnriched()));
            analyses.save(ApplicationAnalysis.builder().applicationId(app.getId()).listingId(listing.getId())
                    .cvVersionId(version.getId()).criteriaVersion(criteria).scoringVersion(scoring)
                    .percent(result.percent()).status(result.status()).resultJson(write(result)).build());
        }
        List<String> supported = result.requirements().stream()
                .filter(r -> r.required() && "SUPPORTED".equals(r.status())).map(AnalysisBuilder.Requirement::label).toList();
        ScoreStatus status = ScoreStatus.of(true, criteria, criteria, scoring, scoring, "NEEDS_REVIEW".equals(result.status()));
        setScore(app.getId(), listing.getId(), result.percent() == null ? 0 : result.percent(), supported, status, criteria);
    }

    /**
     * Stores a calculated score, safely against late background jobs:
     *  1. The vacancy's criteria version is read AGAIN at write time. A job that calculated against an older version records
     *     PENDING_REFRESH, never CURRENT, because the vacancy has moved on.
     *  2. The update only applies while the stored score is not for a NEWER criteria version (scoreCriteriaVersion <= computed), so a
     *     slow job can never overwrite a newer result.
     * It is also a targeted update, so a recruiter's concurrent shortlist decision is never overwritten.
     * Ranking and display additionally compare versions themselves (ScoreStatus.effective), so even a missed update cannot make
     * an old score look current.
     */
    private void setScore(String applicationId, String listingId, Integer percent, List<String> matchedSkills,
                          ScoreStatus statusIfLatest, int computedCriteria) {
        int latest = listings.findById(listingId).map(Listing::getCriteriaVersion).orElse(computedCriteria);
        ScoreStatus status = computedCriteria < latest ? ScoreStatus.PENDING_REFRESH : statusIfLatest;
        Update u = new Update().set("scoreStatus", status.name()).set("scoreCriteriaVersion", computedCriteria);
        if (percent != null) {
            u.set("matchScore", percent).set("scoreScoringVersion", AnalysisBuilder.SCORING_VERSION);
        }
        if (matchedSkills != null) u.set("matchedSkills", matchedSkills);
        mongo.updateFirst(Query.query(Criteria.where("id").is(applicationId).and("scoreCriteriaVersion").lte(computedCriteria)), u, Application.class);
    }

    /** A CV version finished reading: analyse every application that submitted it. */
    public void refreshForCvVersion(String cvVersionId) {
        int page = 0;
        Page<Application> batch;
        do {
            batch = applications.findByCvVersionId(cvVersionId, PageRequest.of(page++, BATCH, Sort.by("id")));
            batch.forEach(this::analyse);
        } while (batch.hasNext());
    }

    /**
     * The vacancy's criteria changed: say so immediately (PENDING_REFRESH), then recalculate in the background. If the
     * background queue is full the scores simply stay PENDING_REFRESH until the recruiter refreshes or the sweeper runs.
     */
    public void refreshForListing(String listingId) {
        mongo.updateMulti(Query.query(Criteria.where("listingId").is(listingId).and("cvVersionId").ne(null)),
                new Update().set("scoreStatus", ScoreStatus.PENDING_REFRESH.name()), Application.class);
        executor.execute(() -> refreshForListingNow(listingId));
    }

    public void refreshForListingNow(String listingId) {
        int page = 0;
        Page<Application> batch;
        do {
            batch = applications.findByListingId(listingId, PageRequest.of(page++, BATCH, Sort.by("id")));
            batch.forEach(this::analyse);
        } while (batch.hasNext());
    }

    /** Recruiter view of one applicant's evidence. Only the company that owns the vacancy may read it. */
    public EvidenceResponse evidenceFor(String applicationId, String companyId) {
        Application app = applications.findById(applicationId).orElseThrow(() -> new ResourceNotFoundException("Application not found"));
        Listing listing = listings.findById(app.getListingId()).orElseThrow(() -> new ResourceNotFoundException("Application not found"));
        if (companyId == null || !companyId.equals(listing.getCompanyId())) {
            throw new ResourceNotFoundException("Application not found");
        }
        CvVersion version = app.getCvVersionId() == null ? null : versions.findById(app.getCvVersionId()).orElse(null);
        Integer number = version == null ? null : version.getVersion();
        String source = version == null ? null : version.getSource();

        if (version == null) {
            return new EvidenceResponse(applicationId, ScoreStatus.LEGACY.name(), null, "LEGACY", List.of(), List.of(),
                    null, List.of(), 0, listing.getCriteriaVersion(), null, null, null,
                    "No submitted CV on record. This application was scored from the profile before submitted CVs were recorded, "
                            + "so there is no current match percentage. You can still review the applicant and shortlist.");
        }
        Optional<ApplicationAnalysis> current = analyses.findByApplicationIdAndCvVersionIdAndCriteriaVersionAndScoringVersion(
                applicationId, version.getId(), listing.getCriteriaVersion(), AnalysisBuilder.SCORING_VERSION);
        Optional<ApplicationAnalysis> any = current.isPresent() ? current : analyses.findFirstByApplicationIdOrderByComputedAtDesc(applicationId);
        if (any.isEmpty()) {
            return new EvidenceResponse(applicationId, ScoreStatus.PENDING_CV.name(), null, null, List.of(), List.of(), null, List.of(),
                    0, listing.getCriteriaVersion(), number, source, null, "The CV is still being read. Check again shortly.");
        }
        ApplicationAnalysis a = any.get();
        AnalysisBuilder.Result r = read(a.getResultJson());
        ScoreStatus status = ScoreStatus.of(true, a.getCriteriaVersion(), listing.getCriteriaVersion(), a.getScoringVersion(),
                AnalysisBuilder.SCORING_VERSION, "NEEDS_REVIEW".equals(a.getStatus()));
        String message = status == ScoreStatus.PENDING_REFRESH
                ? "The vacancy's criteria changed after this was calculated. A refresh is in progress; do not compare this percentage." : null;
        return new EvidenceResponse(applicationId, status.name(), a.getPercent(), a.getStatus(), r.reviewReasons(), r.requirements(),
                r.experience(), r.notes(), a.getCriteriaVersion(), listing.getCriteriaVersion(), number, source, a.getComputedAt(), message);
    }

    /** Recruiter asked to recalculate one applicant (safe to repeat: finished work is reused). */
    public void refreshOne(String applicationId, String companyId) {
        evidenceFor(applicationId, companyId); // ownership check
        applications.findById(applicationId).ifPresent(this::analyse);
    }

    private String write(AnalysisBuilder.Result r) {
        try {
            return mapper.writeValueAsString(r);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private AnalysisBuilder.Result read(String json) {
        try {
            return mapper.readValue(json, AnalysisBuilder.Result.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored analysis could not be read", e);
        }
    }
}
