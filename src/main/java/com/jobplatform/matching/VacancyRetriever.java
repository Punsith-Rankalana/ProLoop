package com.jobplatform.matching;

import com.jobplatform.model.Listing;
import com.jobplatform.model.ListingStatus;
import com.jobplatform.model.Sector;
import com.jobplatform.model.WorkMode;
import com.jobplatform.skills.SkillRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.TextCriteria;
import org.springframework.data.mongodb.core.query.TextQuery;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Finds a BOUNDED shortlist of open vacancies without scanning the collection. It runs a few small, index-backed lookups
 * (one per seeker skill, one per role family, one text lookup), each with its own limit, interleaves their results and
 * cuts the list at the shortlist size. The reranker never sees more than that.
 *
 * Every lookup starts from the same base filter: status OPEN, not expired, a real vacancy sector (so posts that are not
 * vacancies can never appear), the seeker's hard filters, and a location check when the seeker's country is known.
 * Indexes (created by Phase2DataMigration): requiredSkillIds+status+createdAt, preferredSkillIds+..., roleFamilyIds+...,
 * the text index on title/responsibilities/description, and status+openUntil+sector.
 */
@Component
@RequiredArgsConstructor
public class VacancyRetriever {

    static final List<Sector> VACANCY_SECTORS = List.of(Sector.JOB, Sector.INTERNSHIP, Sector.FREELANCING);
    private static final int MAX_TEXT_TERMS = 10;

    private final MongoTemplate mongo;
    private final MatchingProperties props;

    /**
     * @param text optional free text (a search query) used for the text lookup
     * @param country seeker's country or null; when set, vacancies the seeker cannot take are excluded in the query
     */
    public record Request(List<String> skillIds, List<String> roleFamilyIds, String text, SearchFilters filters,
                          String country, boolean includeEmbedding, int limit) {
    }

    public List<Listing> shortlist(Request r) {
        int limit = Math.max(1, Math.min(r.limit(), props.getShortlistSize()));
        List<Query> probes = probes(r, limit, Instant.now());
        List<List<Listing>> results = new ArrayList<>();
        for (Query q : probes) {
            results.add(mongo.find(q, Listing.class));
        }
        return RoundRobin.merge(results, limit, Listing::getId);
    }

    /** The queries that will run. Package-visible so tests can check limits, filters and sort without a database. */
    List<Query> probes(Request r, int limit, Instant now) {
        List<String> skills = firstN(r.skillIds(), props.getMaxSkillProbes());
        List<String> roles = firstN(r.roleFamilyIds(), props.getMaxRoleProbes());
        List<String> terms = terms(r);
        int probeCount = skills.size() + roles.size() + (terms.isEmpty() ? 0 : 1);
        boolean coldStart = probeCount == 0;
        int perProbe = Math.max(20, (int) Math.ceil(2.0 * limit / Math.max(1, probeCount)));

        List<Query> out = new ArrayList<>();
        for (String id : skills) {
            out.add(indexed(r, now, perProbe).addCriteria(Criteria.where("requiredSkillIds").is(id)));
        }
        for (String id : roles) {
            out.add(indexed(r, now, perProbe).addCriteria(Criteria.where("roleFamilyIds").is(id)));
        }
        if (!terms.isEmpty()) {
            TextQuery tq = TextQuery.queryText(TextCriteria.forDefaultLanguage().matchingAny(terms.toArray(new String[0]))).sortByScore();
            tq.addCriteria(base(r, now)).limit(perProbe);
            exclude(tq, r);
            out.add(tq);
        }
        if (coldStart) {
            // A seeker with nothing on the profile still gets the newest matching vacancies, bounded the same way.
            out.add(indexed(r, now, limit));
        }
        return out;
    }

    private Query indexed(Request r, Instant now, int perProbe) {
        Query q = new Query(base(r, now)).with(Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id"))).limit(perProbe);
        exclude(q, r);
        return q;
    }

    private static void exclude(Query q, Request r) {
        if (!r.includeEmbedding()) {
            q.fields().exclude("embedding");
        }
    }

    Criteria base(Request r, Instant now) {
        SearchFilters f = r.filters() == null ? SearchFilters.none() : r.filters();
        List<Criteria> all = new ArrayList<>();
        all.add(Criteria.where("status").is(ListingStatus.OPEN));
        all.add(Criteria.where("openUntil").gt(now));
        all.add(f.sector() != null ? Criteria.where("sector").is(f.sector()) : Criteria.where("sector").in(VACANCY_SECTORS));
        if (f.employmentType() != null) all.add(Criteria.where("employmentType").is(f.employmentType()));
        if (f.workMode() != null) all.add(Criteria.where("workMode").is(f.workMode()));
        if (f.category() != null) all.add(Criteria.where("category").is(f.category()));
        if (r.country() != null && !r.country().isBlank()) all.add(location(r.country().trim()));
        return new Criteria().andOperator(all.toArray(new Criteria[0]));
    }

    /** Remote: open to everyone or lists the seeker's country. On-site and hybrid: same country. Unspecified: kept. */
    private static Criteria location(String country) {
        List<Pattern> names = new ArrayList<>();
        names.add(exact(country));
        for (String any : LocationRules.ANYWHERE) names.add(exact(any));

        Criteria remote = new Criteria().andOperator(
                Criteria.where("workMode").is(WorkMode.REMOTE),
                new Criteria().orOperator(
                        Criteria.where("eligibleLocations").exists(false),
                        Criteria.where("eligibleLocations").size(0),
                        Criteria.where("eligibleLocations").in(names)));
        Criteria office = new Criteria().andOperator(
                Criteria.where("workMode").in(WorkMode.ON_SITE, WorkMode.HYBRID),
                new Criteria().orOperator(
                        Criteria.where("officeCountry").is(null),
                        Criteria.where("officeCountry").regex(exact(country))));
        Criteria unspecified = Criteria.where("workMode").is(null);
        return new Criteria().orOperator(remote, office, unspecified);
    }

    private static Pattern exact(String s) {
        return Pattern.compile("^" + Pattern.quote(s) + "$", Pattern.CASE_INSENSITIVE);
    }

    private static List<String> terms(Request r) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        if (r.text() != null) {
            for (String w : SkillRegistry.words(r.text()).split(" ")) {
                if (w.length() >= 3) out.add(w);
            }
        }
        if (out.isEmpty() && r.skillIds() != null) {
            for (String id : firstN(r.skillIds(), 5)) out.add(SkillRegistry.displayName(id));
        }
        return firstN(new ArrayList<>(out), MAX_TEXT_TERMS);
    }

    private static <T> List<T> firstN(List<T> l, int n) {
        if (l == null) return List.of();
        return l.size() <= n ? l : l.subList(0, n);
    }
}
