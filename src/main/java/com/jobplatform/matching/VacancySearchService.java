package com.jobplatform.matching;

import com.jobplatform.matching.MatchInputs.Candidate;
import com.jobplatform.matching.MatchInputs.Vacancy;
import com.jobplatform.model.*;
import com.jobplatform.skills.RoleRegistry;
import com.jobplatform.skills.SkillRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.*;

/**
 * Ranked vacancies for one seeker. NO AI: no embedding, no Gemini. Steps:
 *   1. a bounded shortlist from indexed lookups (VacancyRetriever, size app.matching.shortlist-size)
 *   2. a second safety check on every shortlisted vacancy (open, not expired, hard filters, location)
 *   3. MatchCore scores each one; seeker preferences only adjust the ORDER, never the score
 *   4. stable order: rank desc, newest first, id
 * Returns one top match (when something is suitable), the rest paginated, and an explained empty state.
 */
@Service
@RequiredArgsConstructor
public class VacancySearchService {

    private final VacancyRetriever retriever;
    private final MatchingProperties props;
    private final Clock clock = Clock.systemUTC();

    public record Card(String id, String title, String companyName, Sector sector, JobCategory category,
                       EmploymentType employmentType, WorkMode workMode, String officeCity, String officeCountry,
                       Integer score, boolean needsReview, boolean topMatch, LocationRules.Fit locationFit,
                       List<String> explanation, List<String> supportedRequired, List<String> notShownRequired,
                       List<String> supportedPreferred, Instant createdAt) {
    }

    public record EmptyState(String message, List<String> activeFilters, List<String> suggestions) {
    }

    /**
     * @param totalItems          vacancies after the top match, among the shortlist
     * @param shortlistReachedCap true when the shortlist was full: more matching vacancies may exist, narrow the filters
     */
    public record Result(Card topMatch, List<Card> items, int page, int size, int totalItems, boolean hasMore,
                         boolean shortlistReachedCap, List<String> notes, EmptyState emptyState) {
    }

    private record Ranked(Card card, double rank, Instant createdAt, String id) {
    }

    public Result search(SeekerProfile seeker, SearchFilters filters, int page, int size) {
        SearchFilters f = filters == null ? SearchFilters.none() : filters;
        int safeSize = Math.max(1, Math.min(size, props.getMaxPageSize()));
        int safePage = Math.max(0, page);

        Run run = run(seeker, f, props.getShortlistSize());
        List<String> notes = new ArrayList<>();
        if (blank(seeker.getCountry())) {
            notes.add("Add your country to your profile so remote eligibility and on-site locations can be checked.");
        }
        if (run.ranked.isEmpty()) {
            return new Result(null, List.of(), safePage, safeSize, 0, false, run.capped, notes, emptyState(seeker, f));
        }

        Card top = withTop(run.ranked.get(0).card());
        List<Card> rest = new ArrayList<>();
        for (int i = 1; i < run.ranked.size(); i++) rest.add(run.ranked.get(i).card());
        int from = Math.min(safePage * safeSize, rest.size());
        int to = Math.min(from + safeSize, rest.size());
        return new Result(top, rest.subList(from, to), safePage, safeSize, rest.size(), to < rest.size(), run.capped, notes, null);
    }

    // ── pipeline ─────────────────────────────────────────────────────────────

    private record Run(List<Ranked> ranked, boolean capped) {
    }

    private Run run(SeekerProfile seeker, SearchFilters f, int limit) {
        List<String> skillIds = seeker.getSkillIds() != null ? seeker.getSkillIds() : SkillRegistry.idsOf(seeker.getSkills());
        List<String> seekerRoles = seekerRoleFamilies(seeker);

        List<Listing> shortlist = retriever.shortlist(new VacancyRetriever.Request(
                skillIds, seekerRoles, null, f, trim(seeker.getCountry()), false, limit));
        boolean capped = shortlist.size() >= limit;

        Candidate candidate = candidateOf(seeker);
        Instant now = Instant.now(clock);
        YearMonth month = YearMonth.now(clock.withZone(ZoneOffset.UTC));
        Set<Sector> preferred = seeker.getPreferredSectors() == null ? Set.of() : new HashSet<>(seeker.getPreferredSectors());

        List<Ranked> ranked = new ArrayList<>();
        for (Listing l : shortlist) {
            if (!stillEligible(l, f, now)) continue;
            LocationRules.Fit fit = LocationRules.check(l.getWorkMode(), l.getEligibleLocations(), l.getOfficeCountry(), seeker.getCountry());
            if (fit == LocationRules.Fit.NOT_ELIGIBLE) continue;

            MatchCore.Breakdown b = MatchCore.score(candidate, vacancyOf(l), props.weights(), month);
            Integer score = b.score();
            if (score == null) {
                // Nothing to score against: only keep it when the title is in a role family the seeker works in.
                boolean sameRole = l.getRoleFamilyIds() != null && l.getRoleFamilyIds().stream().anyMatch(seekerRoles::contains);
                if (!sameRole) continue;
            } else if (score < props.getMinScore()) {
                continue;
            }

            double bonus = 0;
            if (preferred.contains(l.getSector())) bonus += 5;
            if (l.getWorkMode() != WorkMode.REMOTE && LocationRules.sameCity(l.getOfficeCity(), seeker.getCity())) bonus += 3;
            double rank = score == null ? -1 : score + bonus;

            ranked.add(new Ranked(card(l, b, fit), rank, l.getCreatedAt(), l.getId()));
        }
        ranked.sort(Comparator.comparingDouble(Ranked::rank).reversed()
                .thenComparing(Ranked::createdAt, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(Ranked::id, Comparator.nullsLast(Comparator.naturalOrder())));
        return new Run(ranked, capped);
    }

    /** Never trust the query alone: closed, expired and filter-breaking vacancies are dropped here too. */
    private static boolean stillEligible(Listing l, SearchFilters f, Instant now) {
        if (l.getStatus() != ListingStatus.OPEN) return false;
        if (l.getOpenUntil() == null || !l.getOpenUntil().isAfter(now)) return false;
        if (l.getSector() == null) return false;
        if (f.sector() != null && l.getSector() != f.sector()) return false;
        if (f.employmentType() != null && l.getEmploymentType() != f.employmentType()) return false;
        if (f.workMode() != null && l.getWorkMode() != f.workMode()) return false;
        return f.category() == null || l.getCategory() == f.category();
    }

    /** Criteria of a listing, shared with the chat fit check so both use the same inputs. */
    public static Vacancy vacancyOf(Listing l) {
        List<String> required = l.getRequiredSkillIds() != null ? l.getRequiredSkillIds() : SkillRegistry.idsOf(l.getRequiredSkills());
        List<String> preferredIds = l.getPreferredSkillIds() != null ? l.getPreferredSkillIds() : SkillRegistry.idsOf(l.getPreferredSkills());
        List<String> roles = l.getRoleFamilyIds() != null ? l.getRoleFamilyIds() : RoleRegistry.familiesFor(l.getTitle());
        Map<String, String> labels = new HashMap<>();
        for (List<String> names : Arrays.asList(l.getRequiredSkills(), l.getPreferredSkills())) {
            if (names != null) for (String n : names) labels.putIfAbsent(SkillRegistry.idFor(n), n);
        }
        int years = Math.max(0, l.getRequiredExperienceYears());
        boolean entry = l.getSector() == Sector.INTERNSHIP || years <= 1;
        return new Vacancy(l.getTitle(), required, labels, preferredIds, roles, l.getResponsibilities(), years,
                l.isExperienceRequired(), entry);
    }

    /** Evidence of a seeker profile, shared with the chat fit check. */
    public static Candidate candidateOf(SeekerProfile seeker) {
        List<String> skillIds = seeker.getSkillIds() != null ? seeker.getSkillIds() : SkillRegistry.idsOf(seeker.getSkills());
        return Candidate.of(skillIds, seeker.getExperience(), seeker.getProjects(), seeker.getCoursework(),
                seeker.getYearsOfExperience());
    }

    private static Card card(Listing l, MatchCore.Breakdown b, LocationRules.Fit fit) {
        return new Card(l.getId(), l.getTitle(), l.getCompanyName(), l.getSector(), l.getCategory(), l.getEmploymentType(),
                l.getWorkMode(), l.getOfficeCity(), l.getOfficeCountry(), b.score(), b.needsReview(), false, fit,
                MatchExplainer.lines(b, fit), b.supportedRequired(), b.notShownRequired(), b.supportedPreferred(), l.getCreatedAt());
    }

    private static Card withTop(Card c) {
        return new Card(c.id(), c.title(), c.companyName(), c.sector(), c.category(), c.employmentType(), c.workMode(),
                c.officeCity(), c.officeCountry(), c.score(), c.needsReview(), true, c.locationFit(), c.explanation(),
                c.supportedRequired(), c.notShownRequired(), c.supportedPreferred(), c.createdAt());
    }

    // ── empty state ──────────────────────────────────────────────────────────

    /**
     * When nothing matches and filters are on, say which single filter, if removed, would bring results. Only runs on an
     * empty result, with a small shortlist, so it adds at most one extra bounded lookup per active filter.
     */
    private EmptyState emptyState(SeekerProfile seeker, SearchFilters f) {
        List<String> active = f.active();
        List<String> suggestions = new ArrayList<>();
        for (String name : active) {
            int n = run(seeker, f.without(name), props.getRelaxCheckSize()).ranked().size();
            if (n > 0) suggestions.add("Removing the " + label(name) + " filter would show " + n + (n >= props.getRelaxCheckSize() ? "+" : "")
                    + " vacanc" + (n == 1 ? "y" : "ies") + ".");
        }
        String message = active.isEmpty()
                ? "No open vacancy matches your profile well enough yet. Add skills, work history, projects or coursework to your profile, or browse all listings."
                : "No open vacancy matches your filters and profile.";
        return new EmptyState(message, active, suggestions);
    }

    private static String label(String filter) {
        return switch (filter) {
            case "workMode" -> "work mode";
            case "employmentType" -> "full-time / part-time";
            case "category" -> "category";
            default -> "track";
        };
    }

    private static List<String> seekerRoleFamilies(SeekerProfile s) {
        LinkedHashSet<String> roles = new LinkedHashSet<>();
        if (s.getExperience() != null) {
            for (Experience e : s.getExperience()) roles.addAll(RoleRegistry.familiesFor(e.getRole()));
        }
        return new ArrayList<>(roles);
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static String trim(String s) {
        return blank(s) ? null : s.trim();
    }
}
