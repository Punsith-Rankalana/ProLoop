// MongoDB query-plan check for the standard Listings page and the ranked-applicants query.
//
//   mongosh "mongodb://localhost:27017" --quiet --eval "var N=200000" scripts/explain-listings.js
//
// Use a THROW-AWAY database (default proloop_explain): it inserts N synthetic listings. It builds the same indexes as
// Phase6DataMigration, runs the real query shapes with explain("executionStats"), prints the result, and exits non-zero
// if a plan reads far more than it returns or needs an in-memory sort. Report N and the timings with the result: a plan checked at
// this size says nothing certain about 10 million documents.
const dbName = typeof DB !== 'undefined' ? DB : 'proloop_explain';
const total = typeof N !== 'undefined' ? N : 200000;
const d = db.getSiblingDB(dbName);
const now = new Date();
const sectors = ['JOB', 'INTERNSHIP', 'FREELANCING'];
const skills = ['postman', 'selenium', 'java', 'sql', 'react', 'jira', 'docker', 'python'];

print(`Database ${dbName}, ${total} synthetic listings`);
d.listings.drop();
d.applications.drop();
const batch = [];
for (let i = 0; i < total; i++) {
  const open = i % 10 !== 0;                                   // 10% closed
  const expired = i % 25 === 0;                                // 4% past their closing time
  batch.push({
    title: `Listing ${i}`, status: open ? 'OPEN' : 'CLOSED', sector: sectors[i % 3],
    createdAt: new Date(now.getTime() - i * 60000), openUntil: expired ? new Date(now.getTime() - 86400000) : new Date('9999-12-31T00:00:00Z'),
    requiredSkillIds: [skills[i % 8], skills[(i * 3) % 8]], roleFamilyIds: ['qa-testing'], embedding: [],
  });
  if (batch.length === 5000) { d.listings.insertMany(batch.splice(0)); }
}
if (batch.length) d.listings.insertMany(batch);

// the same indexes the migration creates
d.listings.createIndex({ status: 1, createdAt: -1, _id: -1, openUntil: 1 }, { name: 'browse_open_new' });
d.listings.createIndex({ status: 1, sector: 1, createdAt: -1, _id: -1, openUntil: 1 }, { name: 'browse_sector_new' });
d.listings.createIndex({ requiredSkillIds: 1, status: 1, createdAt: -1 }, { name: 'req_skill_open_new' });
d.applications.createIndex({ listingId: 1, scoreCriteriaVersion: 1, matchScore: -1, appliedAt: 1 }, { name: 'listing_ranked' });

let bad = 0;
function plan(name, cursor) {
  const ex = cursor.explain('executionStats');
  const s = ex.executionStats;
  const text = JSON.stringify(ex.queryPlanner.winningPlan);
  const ixscan = text.includes('IXSCAN');
  const collscan = text.includes('COLLSCAN');
  const sort = text.includes('"stage":"SORT"');
  const ratio = s.nReturned > 0 ? s.totalDocsExamined / s.nReturned : s.totalDocsExamined;
  const ok = ixscan && !collscan && !sort && s.totalDocsExamined <= Math.max(50, s.nReturned * 5);
  if (!ok) bad++;
  print(`${ok ? 'OK  ' : 'BAD '} ${name}: index=${ixscan} collscan=${collscan} memorySort=${sort} returned=${s.nReturned} keysExamined=${s.totalKeysExamined} docsExamined=${s.totalDocsExamined} (${ratio.toFixed(1)}x) ${s.executionTimeMillis} ms`);
}

const first = d.listings.find({ status: 'OPEN', openUntil: { $gt: now } }, { embedding: 0 }).sort({ createdAt: -1, _id: -1 }).limit(11);
plan('Listings page 1 (all tracks)', first);
const last = d.listings.find({ status: 'OPEN', openUntil: { $gt: now } }).sort({ createdAt: -1, _id: -1 }).limit(10).toArray().pop();
plan('Listings page 2 (keyset cursor)', d.listings.find({
  status: 'OPEN', openUntil: { $gt: now },
  $or: [{ createdAt: { $lt: last.createdAt } }, { createdAt: last.createdAt, _id: { $lt: last._id } }],
}, { embedding: 0 }).sort({ createdAt: -1, _id: -1 }).limit(11));
plan('Listings page 1 (internships only)', d.listings.find({ status: 'OPEN', sector: 'INTERNSHIP', openUntil: { $gt: now } }, { embedding: 0 }).sort({ createdAt: -1, _id: -1 }).limit(11));
plan('Recommendation probe (one skill, newest first, limit 40)', d.listings.find({ requiredSkillIds: 'postman', status: 'OPEN', openUntil: { $gt: now } }, { embedding: 0 }).sort({ createdAt: -1, _id: -1 }).limit(40));

// recommendations read at most (skill probes + role probes + 1) x per-probe limit documents before the reranker
print('Bound check: at most 8 skill + 3 role + 1 text probes, each limited (see VacancyRetrieverTest); the shortlist is cut to app.matching.shortlist-size (200) BEFORE reranking.');

d.applications.insertMany(Array.from({ length: 5000 }, (_, i) => ({
  listingId: 'L1', status: 'PENDING', scoreStatus: 'CURRENT', scoreCriteriaVersion: 2, scoreScoringVersion: 1, matchScore: i % 100, appliedAt: new Date(now.getTime() - i * 1000),
})));
plan('Ranked applicants (one listing, current criteria)', d.applications.find({ listingId: 'L1', scoreCriteriaVersion: 2 }).sort({ matchScore: -1, appliedAt: 1 }).limit(20));

print(bad === 0 ? `\nALL PLANS OK at ${total} listings` : `\n${bad} PLAN(S) NEED ATTENTION`);
quit(bad === 0 ? 0 : 1);
