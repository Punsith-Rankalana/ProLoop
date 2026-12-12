#!/usr/bin/env node
/**
 * End-to-end smoke test of the whole recruiter and seeker flow, over HTTP, against a RUNNING backend.
 *
 *   node scripts/e2e-smoke.mjs [baseUrl]            default http://localhost:8082
 *   node scripts/e2e-smoke.mjs --no-ai [baseUrl]    use hand-made exams instead of generating one
 *
 * Start the backend against a TEST database, with the mock AI provider, so no key or cost is involved:
 *   MONGODB_URI=mongodb://localhost:27017/proloop_e2e ./mvnw spring-boot:run -Dspring-boot.run.profiles=mock-ai
 *
 * It creates throw-away users with random e-mail addresses. Needs Node 18+. Exit code 0 = every check passed.
 */
const args = process.argv.slice(2);
const noAi = args.includes('--no-ai');
const base = (args.find((a) => !a.startsWith('--')) || 'http://localhost:8082').replace(/\/$/, '');
const stamp = Date.now().toString(36);
let failures = 0;
let step = 0;

const log = (ok, name, detail = '') => {
  step += 1;
  if (!ok) failures += 1;
  console.log(`${ok ? 'PASS' : 'FAIL'} ${String(step).padStart(2, '0')} ${name}${!ok && detail ? `  -> ${detail}` : ''}`);
};
const check = (cond, name, detail) => log(!!cond, name, detail);

async function api(method, path, token, body) {
  const res = await fetch(base + path, {
    method,
    headers: { ...(body ? { 'Content-Type': 'application/json' } : {}), ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: body ? JSON.stringify(body) : undefined,
  });
  let data = null;
  try { data = await res.json(); } catch { /* empty body */ }
  return { status: res.status, ok: res.ok, data };
}

async function user(role, label) {
  const email = `${label}.${stamp}@example.test`;
  const password = 'Passw0rd!123';
  const reg = await api('POST', '/api/auth/register', null, { name: `${label} ${stamp}`, email, password, role });
  if (!reg.ok) throw new Error(`register ${role} failed: ${reg.status} ${JSON.stringify(reg.data)}`);
  return { token: reg.data.token, id: reg.data.userId };
}

async function until(fn, tries = 20, ms = 500) {
  for (let i = 0; i < tries; i += 1) {
    const v = await fn();
    if (v) return v;
    await new Promise((r) => setTimeout(r, ms));
  }
  return null;
}

const listingBody = (title) => ({
  title, description: `We need a ${title} to test APIs with Postman and write test cases. Selenium is a plus. Part-time and remote.`,
  sector: 'INTERNSHIP', category: 'QA_TESTING', employmentType: 'PART_TIME', workMode: 'REMOTE',
  requiredSkills: ['Postman', 'API Testing'], preferredSkills: ['Selenium'],
  responsibilities: ['Write test cases for new features', 'Report bugs'], requiredExperienceYears: 0, experienceRequired: false,
});

async function main() {
  console.log(`Base URL: ${base}   AI exam generation: ${noAi ? 'off (hand-made exams)' : 'on (needs the mock-ai profile or a key)'}\n`);

  // ── recruiter publishes a QA vacancy ───────────────────────────────────────
  const company = await user('COMPANY', 'company');
  const other = await user('COMPANY', 'othercompany');
  await api('PUT', '/api/profile/company', company.token, { companyName: `Acme ${stamp}`, description: 'Test company', location: 'Colombo' });
  const a = await api('POST', '/api/listings', company.token, listingBody('QA Intern'));
  check(a.ok && a.data?.id, 'recruiter publishes vacancy A', JSON.stringify(a.data));
  const listingA = a.data.id;
  const b = await api('POST', '/api/listings', company.token, listingBody('QA Tester'));
  const listingB = b.data?.id;
  check(!!listingB, 'recruiter publishes vacancy B (source of an exam to copy)');

  // ── seeker finds it ────────────────────────────────────────────────────────
  const seeker = await user('STUDENT', 'seeker');
  const prof = await api('PUT', '/api/profile/seeker', seeker.token, {
    skills: ['Postman', 'API Testing'], yearsOfExperience: 1, country: 'Sri Lanka', city: 'Colombo', preferredSectors: ['INTERNSHIP'],
    coursework: ['Software Testing'],
    experience: [{ role: 'QA Tester', organization: 'Freelance', duration: '1 year', description: 'Tested REST APIs with Postman and wrote test cases' }],
    projects: [{ title: 'Shop API tests', description: 'Postman collection with Selenium checks' }],
  });
  check(prof.ok, 'seeker saves a profile', JSON.stringify(prof.data));

  const page = await api('GET', '/api/listings?size=5', seeker.token);
  check(page.ok && Array.isArray(page.data?.items) && page.data.items.some((l) => l.id === listingA), 'Listings page returns a server-side page containing the vacancy', JSON.stringify(page.data)?.slice(0, 200));
  check(page.data?.items?.length <= 5 && 'hasMore' in (page.data || {}), 'the page honours size and reports hasMore');
  const bad = await api('GET', '/api/listings?cursor=not-a-cursor', seeker.token);
  check(bad.status === 400, 'a tampered page cursor is rejected', String(bad.status));

  const matches = await api('GET', '/api/matching/vacancies?remoteOnly=true&partTimeOnly=true', seeker.token);
  check(matches.ok && matches.data?.topMatch?.id === listingA || matches.data?.topMatch?.id === listingB || matches.data?.items?.some((c) => c.id === listingA),
    'recommendations (remote + part-time only) include the vacancy', JSON.stringify(matches.data)?.slice(0, 200));

  // ── seeker checks fit using a selected CV ─────────────────────────────────
  const cv = await api('POST', '/api/cv/versions/builder', seeker.token, { label: 'QA CV' });
  check(cv.ok && cv.data?.id, 'seeker saves a CV version', JSON.stringify(cv.data));
  const fit = await api('POST', '/api/chat/actions', seeker.token, { action: 'CHECK_FIT', listingId: listingA, evidenceSource: 'CV', cvVersionId: cv.data?.id });
  check(fit.ok && fit.data?.evidence?.source === 'CV' && fit.data?.fitReport, 'chat "Check my fit" uses the selected CV and says so', JSON.stringify(fit.data?.evidence));
  const stolen = await api('POST', '/api/chat/actions', other.token, { action: 'CHECK_FIT', listingId: listingA, evidenceSource: 'CV', cvVersionId: cv.data?.id });
  check(stolen.status === 403 || stolen.status === 404, 'another user cannot use that CV in the chat', String(stolen.status));

  // ── apply ──────────────────────────────────────────────────────────────────
  const apply = await api('POST', '/api/applications', seeker.token, { listingId: listingA, cvVersionId: cv.data?.id, coverNote: 'Hello' });
  check(apply.ok && apply.data?.id, 'seeker applies with the chosen CV version', JSON.stringify(apply.data));
  const appId = apply.data?.id;

  // ── recruiter reviews the CURRENT score ───────────────────────────────────
  const ranked = await until(async () => {
    const r = await api('GET', `/api/listings/${listingA}/matches?group=ranked`, company.token);
    return r.ok && r.data?.items?.find((x) => x.applicationId === appId) ? r.data : null;
  });
  const row = ranked?.items?.find((x) => x.applicationId === appId);
  check(row && row.rank === 1 && typeof row.matchScore === 'number', 'applicant appears in the CURRENT ranking with a rank and a percentage', JSON.stringify(row));
  const ev = await api('GET', `/api/applications/${appId}/evidence`, company.token);
  check(ev.ok && ev.data?.requirements?.some((r) => r.status === 'SUPPORTED'), 'recruiter sees matched requirements with evidence', JSON.stringify(ev.data)?.slice(0, 200));
  const otherEv = await api('GET', `/api/applications/${appId}/evidence`, other.token);
  check(otherEv.status === 404, 'another company cannot see the evidence', String(otherEv.status));
  const otherMatches = await api('GET', `/api/listings/${listingA}/matches`, other.token);
  check(otherMatches.status === 404, 'another company cannot see the ranking', String(otherMatches.status));
  const cvPath = await api('GET', `/api/cv/application/${appId}`, other.token);
  check(cvPath.status === 404, 'another company cannot download the CV', String(cvPath.status));
  const oldUrl = await fetch(`${base}/uploads/cv/anything.pdf`);
  check([401, 403].includes(oldUrl.status), 'old public CV URLs stay blocked', String(oldUrl.status));

  // ── an edit changes the criteria: old scores must not stay "current" ──────
  const edit = await api('PUT', `/api/listings/${listingA}`, company.token, { ...listingBody('QA Intern'), requiredSkills: ['Postman', 'API Testing', 'Jira'] });
  check(edit.ok, 'recruiter edits the requirements', JSON.stringify(edit.data)?.slice(0, 160));
  const afterEdit = await api('GET', `/api/listings/${listingA}/matches?group=ranked`, company.token);
  const staleRow = afterEdit.data?.items?.find((x) => x.applicationId === appId);
  const settled = await until(async () => {
    const r = await api('GET', `/api/listings/${listingA}/matches?group=ranked`, company.token);
    return r.data?.items?.find((x) => x.applicationId === appId) ? r.data : null;
  }, 20, 500);
  check(!staleRow || staleRow.scoreCriteriaVersion === afterEdit.data.listingCriteriaVersion, 'nothing in the ranking carries a score from older criteria');
  check(settled?.items?.find((x) => x.applicationId === appId)?.scoreCriteriaVersion === settled?.listingCriteriaVersion, 'the score is recalculated for the new criteria');

  // ── shortlist, copy + approve an exam, assign ─────────────────────────────
  const sl = await api('PUT', `/api/applications/${appId}/status`, company.token, { status: 'SHORTLISTED' });
  check(sl.ok, 'recruiter shortlists the seeker', JSON.stringify(sl.data)?.slice(0, 160));

  let examB;
  if (noAi) {
    examB = await api('POST', `/api/exams/listing/${listingB}`, company.token, {
      title: 'QA basics', timeLimitMinutes: 20,
      questions: [
        { type: 'MULTIPLE_CHOICE', text: 'What does an API test check?', options: ['Responses', 'Colours', 'Printers'], correctOptionIndex: 0, points: 2 },
        { type: 'OPEN_ENDED', text: 'Write 3 test cases for a login page.', points: 4, rubric: [{ criterion: 'Valid case', points: 2 }, { criterion: 'Invalid case', points: 2 }], answerKey: 'Valid, invalid, empty fields.' },
      ],
    });
    check(examB.ok && examB.data?.id, 'recruiter builds an exam on vacancy B by hand', JSON.stringify(examB.data)?.slice(0, 160));
    examB = examB.data;
  } else {
    const g = await api('POST', '/api/exams/drafts/generate', company.token, { listingId: listingB, skills: ['Postman'], difficulty: 'EASY', questionCount: 4, questionTypes: ['MULTIPLE_CHOICE', 'OPEN_ENDED'], durationMinutes: 20 });
    check(g.ok && g.data?.questions?.length > 0, 'AI drafts an exam for vacancy B (mock provider)', JSON.stringify(g.data)?.slice(0, 160));
    const ap = await api('POST', `/api/exams/drafts/${g.data?.id}/approve`, company.token);
    check(ap.ok && ap.data?.approvedExamId, 'recruiter approves it', JSON.stringify(ap.data)?.slice(0, 160));
    examB = { id: ap.data?.approvedExamId };
  }

  const copy = await api('POST', `/api/exams/drafts/from-exam/${examB.id}?listingId=${listingA}`, company.token);
  check(copy.ok && copy.data?.listingId === listingA && !copy.data?.approvedExamId, 'recruiter copies the exam to vacancy A as an unapproved draft', JSON.stringify(copy.data)?.slice(0, 160));
  const tooEarly = await api('POST', `/api/exams/listing/${listingA}/assignments`, company.token, { applicationIds: [appId] });
  check(tooEarly.status === 404, 'it cannot be assigned before it is approved', String(tooEarly.status));
  const foreign = await api('POST', `/api/exams/drafts/from-exam/${examB.id}?listingId=${listingA}`, other.token);
  check(foreign.status === 404, 'another company cannot copy it', String(foreign.status));
  const appr = await api('POST', `/api/exams/drafts/${copy.data?.id}/approve`, company.token);
  check(appr.ok && appr.data?.approvedExamId, 'recruiter approves the copy for vacancy A', JSON.stringify(appr.data)?.slice(0, 160));
  const assign = await api('POST', `/api/exams/listing/${listingA}/assignments`, company.token, { applicationIds: [appId] });
  check(assign.ok && assign.data?.assigned?.length === 1, 'recruiter assigns it to the shortlisted seeker', JSON.stringify(assign.data)?.slice(0, 160));

  // ── seeker takes the exam ─────────────────────────────────────────────────
  const exam = await api('GET', `/api/exams/listing/${listingA}`, seeker.token);
  check(exam.ok && exam.data?.id && !JSON.stringify(exam.data).includes('correctOptionIndex') && !JSON.stringify(exam.data).includes('answerKey'),
    'seeker sees the assigned exam without answer keys', JSON.stringify(exam.data)?.slice(0, 160));
  const qs = exam.data?.questions || [];
  const submit = await api('POST', `/api/exams/${exam.data?.id}/attempt`, seeker.token, {
    answers: qs.map(() => 0), textAnswers: qs.map((q) => (q.type === 'OPEN_ENDED' ? 'Open the page, enter valid then invalid credentials, check the messages.' : null)),
  });
  check(submit.ok && typeof submit.data?.score === 'number', 'seeker submits the exam', JSON.stringify(submit.data)?.slice(0, 160));

  // ── recruiter marks the written answer ────────────────────────────────────
  const attempts = await api('GET', `/api/exams/listing/${listingA}/attempts`, company.token);
  const att = attempts.data?.find((x) => x.reviewItems?.length > 0);
  if (att) {
    const mark = await api('PUT', `/api/exams/attempts/${att.id}/review`, company.token, { scores: att.reviewItems.map((it) => ({ questionIndex: it.index, points: it.points, comment: 'Good' })) });
    check(mark.ok && mark.data?.reviewStatus === 'REVIEWED', 'recruiter marks the written answers; the score becomes final', JSON.stringify(mark.data)?.slice(0, 160));
  } else {
    log(true, 'no written questions in this exam, nothing to mark');
  }

  console.log(`\n${failures === 0 ? 'ALL CHECKS PASSED' : `${failures} CHECK(S) FAILED`}`);
  process.exit(failures === 0 ? 0 : 1);
}

main().catch((e) => { console.error('Script error:', e.message); process.exit(2); });
