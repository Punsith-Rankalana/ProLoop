package com.jobplatform.listing;

import com.jobplatform.model.Sector;
import com.jobplatform.skills.SkillRegistry;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.TextCriteria;
import org.springframework.data.mongodb.core.query.TextQuery;
import com.jobplatform.model.ListingStatus;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * The database query behind the standard Listings page. Everything that decides WHICH listings appear is applied by the
 * database before a page is cut: open status, closing time, track, search words and the cursor. The page is read newest first
 * with the id as a tie-breaker (a total order), and one extra row is fetched so the caller can tell whether there is a next page.
 *
 * Indexes that serve it (see Phase6DataMigration):
 *   status, createdAt desc, _id desc, openUntil           (all tracks)
 *   status, sector, createdAt desc, _id desc, openUntil   (one track)
 * Equality fields first, then the sort fields, then the closing-time range, so the sort needs no in-memory step. Search by words
 * uses the listings text index and sorts the (small) set of matches in memory. A search word that names a known skill filters on
 * the indexed skill ids instead.
 */
public final class ListingBrowseQuery {

    private ListingBrowseQuery() {
    }

    public static Query build(Sector sector, String search, ListingCursor cursor, int pageSize, Instant now) {
        List<Criteria> all = new ArrayList<>();
        all.add(Criteria.where("status").is(ListingStatus.OPEN));
        all.add(Criteria.where("openUntil").gt(now));
        if (sector != null) all.add(Criteria.where("sector").is(sector));
        if (cursor != null) {
            Date at = new Date(cursor.createdAtMillis());
            all.add(new Criteria().orOperator(
                    Criteria.where("createdAt").lt(at),
                    new Criteria().andOperator(Criteria.where("createdAt").is(at), Criteria.where("id").lt(cursor.id()))));
        }

        String words = search == null ? "" : search.trim();
        Query q;
        if (!words.isEmpty() && SkillRegistry.isKnown(SkillRegistry.idFor(words))) {
            all.add(Criteria.where("requiredSkillIds").is(SkillRegistry.idFor(words)));
            q = new Query();
        } else if (!words.isEmpty()) {
            q = TextQuery.queryText(TextCriteria.forDefaultLanguage().matchingAny(words.split("\\s+")));
        } else {
            q = new Query();
        }
        q.addCriteria(new Criteria().andOperator(all.toArray(new Criteria[0])));
        q.with(Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        q.limit(pageSize + 1);
        q.fields().exclude("embedding");
        return q;
    }
}
