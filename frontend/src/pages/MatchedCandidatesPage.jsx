import { useEffect, useState } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import { getMatches, getListing } from '../api/listingApi'
import { getSeekerRatings } from '../api/ratingApi'
import { openCv } from '../api/cvApi'

const WHY = {
  PENDING_CV: 'The CV is still being read. No percentage yet.',
  PENDING_REFRESH: 'The vacancy changed after this was calculated. It is being recalculated and cannot be compared yet.',
  LEGACY: 'Scored from the profile before submitted CVs were recorded. Not comparable with current scores.',
}

const scoreColor = (s) => (s >= 70 ? 'var(--success)' : s >= 40 ? 'var(--accent)' : 'var(--ink-muted)')

function Person({ c, ratings, badge }) {
  return (
    <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
      <div style={{ width: '40px', height: '40px', borderRadius: '50%', background: 'var(--primary-soft)', color: 'var(--primary)', fontWeight: 700, display: 'flex', alignItems: 'center', justifyContent: 'center', flexShrink: 0 }}>
        {c.name?.[0]?.toUpperCase() ?? '?'}
      </div>
      <div>
        <div style={{ fontWeight: 600, fontFamily: 'var(--font-display)' }}>{c.name} {badge}</div>
        {ratings?.totalRatings > 0
          ? <div style={{ fontSize: '0.78rem', color: 'var(--ink-muted)' }}>⭐ {ratings.averageScore.toFixed(1)} ({ratings.totalRatings})</div>
          : <div style={{ fontSize: '0.78rem', color: 'var(--ink-light)' }}>No ratings yet</div>}
      </div>
    </div>
  )
}

function Actions({ c, listingId, navigate }) {
  return (
    <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap', marginTop: '8px' }}>
      <button className="btn btn--outline btn--sm" onClick={() => navigate(`/listings/${listingId}/applications`)}>Review &amp; shortlist</button>
      {c.githubLink && <a href={c.githubLink} target="_blank" rel="noreferrer" className="btn btn--ghost btn--sm">GitHub ↗</a>}
      {c.hasCv
        ? <button className="btn btn--ghost btn--sm" onClick={() => openCv(`/cv/application/${c.applicationId}`).catch(() => {})}>CV{c.cvVersionNumber ? ` v${c.cvVersionNumber}` : ''} ↗</button>
        : <span style={{ fontSize: '0.78rem', color: 'var(--ink-muted)', alignSelf: 'center' }}>No submitted CV on record.</span>}
    </div>
  )
}

export default function MatchedCandidatesPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [listing, setListing] = useState(null)
  const [ranked, setRanked] = useState({ items: [], page: 0, hasMore: false, total: 0 })
  const [unranked, setUnranked] = useState({ items: [], page: 0, hasMore: false, total: 0 })
  const [criteria, setCriteria] = useState(null)
  const [ratingsMap, setRatingsMap] = useState({})
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState('')

  const loadRatings = (cands) => {
    Promise.allSettled(cands.map((c) => getSeekerRatings(c.userId))).then((results) => {
      setRatingsMap((prev) => {
        const map = { ...prev }
        results.forEach((r, i) => { if (r.status === 'fulfilled') map[cands[i].userId] = r.value.data })
        return map
      })
    })
  }

  const fetchGroup = async (group, page, append) => {
    const res = await getMatches(id, { group, page, size: 20 })
    const d = res.data
    const set = group === 'ranked' ? setRanked : setUnranked
    set((prev) => ({
      items: append ? [...prev.items, ...d.items.filter((n) => !prev.items.some((p) => p.applicationId === n.applicationId))] : d.items,
      page: d.page, hasMore: d.hasMore, total: d.totalItems,
    }))
    setCriteria(d.listingCriteriaVersion)
    // the other group's total is always supplied, so both headings are right after one request
    ;(group === 'ranked' ? setUnranked : setRanked)((prev) => ({ ...prev, total: group === 'ranked' ? d.unrankedTotal : d.rankedTotal }))
    loadRatings(d.items)
  }

  useEffect(() => {
    Promise.all([getListing(id), fetchGroup('ranked', 0, false), fetchGroup('unranked', 0, false)])
      .then(([lr]) => setListing(lr.data))
      .catch(() => {})
      .finally(() => setLoading(false))
  }, [id]) // eslint-disable-line react-hooks/exhaustive-deps

  const more = async (group, state) => {
    setBusy(group)
    try { await fetchGroup(group, state.page + 1, true) } catch {} finally { setBusy('') }
  }

  return (
    <>
      <Navbar />
      <div className="page-shell page-shell--wide">
        <div className="page-shell__left"><ProfileSidebar /></div>
        <div>
          <button className="btn btn--ghost btn--sm" style={{ marginBottom: '12px' }} onClick={() => navigate('/listings/my')}>← Back to listings</button>
          {listing && <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700, marginBottom: '4px' }}>{listing.title}</h2>}

          <div style={{ display: 'flex', gap: '4px', marginBottom: '16px', borderBottom: '1px solid var(--border)' }}>
            {[{ label: 'Applications', path: `/listings/${id}/applications` }, { label: 'Ranked Applicants', path: `/listings/${id}/matches` }].map((tab) => {
              const active = window.location.pathname === tab.path
              return (
                <button key={tab.label} onClick={() => navigate(tab.path)}
                  style={{ background: 'none', border: 'none', cursor: 'pointer', padding: '8px 4px', marginRight: '20px', fontWeight: active ? 700 : 400, fontSize: '0.9rem', color: active ? 'var(--primary)' : 'var(--ink-muted)', borderBottom: active ? '2px solid var(--primary)' : '2px solid transparent' }}>
                  {tab.label}
                </button>
              )
            })}
          </div>

          {loading && <p style={{ color: 'var(--ink-muted)' }}>Loading…</p>}

          {!loading && (
            <>
              <h3 style={{ fontSize: '0.95rem', margin: '0 0 2px' }}>Current ranking ({ranked.total})</h3>
              <p style={{ fontSize: '0.8rem', color: 'var(--ink-muted)', margin: '0 0 10px' }}>
                Only scores that are ready and were calculated against this vacancy's current requirements{criteria != null && ` (version ${criteria})`} are ranked.
                You decide who to shortlist.
              </p>
              {ranked.items.length === 0 && (
                <div className="card" style={{ padding: '24px', textAlign: 'center', marginBottom: '16px' }}>
                  <p style={{ color: 'var(--ink-muted)', fontWeight: 600 }}>No applicants are in the current ranking yet.</p>
                </div>
              )}
              {ranked.items.map((c) => (
                <div key={c.applicationId} className="feed-card" style={{ cursor: 'default', marginBottom: '8px' }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: '10px', gap: '8px' }}>
                    <Person c={c} ratings={ratingsMap[c.userId]} badge={c.scoreStatus === 'NEEDS_REVIEW' ? <span style={{ fontSize: '0.7rem', color: '#7a5200' }}>Needs review</span> : null} />
                    <span style={{ fontSize: '0.8rem', fontFamily: 'var(--font-mono)', color: 'var(--ink-muted)' }}>#{c.rank}</span>
                  </div>
                  <div className="score-bar" style={{ marginBottom: '10px' }}>
                    <div className="score-bar__track"><div className="score-bar__fill" style={{ width: `${c.matchScore}%`, background: scoreColor(c.matchScore) }} /></div>
                    <span className="score-bar__label" style={{ color: scoreColor(c.matchScore) }}>{c.matchScore}%</span>
                  </div>
                  {c.matchedSkills?.length > 0 && (
                    <div style={{ display: 'flex', flexWrap: 'wrap', gap: '4px' }}>{c.matchedSkills.map((s) => <span key={s} className="skill-tag skill-tag--match">{s}</span>)}</div>
                  )}
                  <Actions c={c} listingId={id} navigate={navigate} />
                </div>
              ))}
              {ranked.hasMore && <button className="btn btn--outline" disabled={busy === 'ranked'} onClick={() => more('ranked', ranked)}>{busy === 'ranked' ? 'Loading…' : 'Load more ranked'}</button>}

              {unranked.total > 0 && (
                <>
                  <h3 style={{ fontSize: '0.95rem', margin: '24px 0 2px' }}>Not in the current ranking ({unranked.total})</h3>
                  <p style={{ fontSize: '0.8rem', color: 'var(--ink-muted)', margin: '0 0 10px' }}>
                    These have no rank number and no current percentage. You can still review and shortlist them.
                  </p>
                  {unranked.items.map((c) => (
                    <div key={c.applicationId} className="feed-card" style={{ cursor: 'default', marginBottom: '8px', background: 'var(--surface-2, #f7f7f8)' }}>
                      <Person c={c} ratings={ratingsMap[c.userId]} />
                      <p style={{ fontSize: '0.82rem', color: '#7a5200', margin: '8px 0 0' }}>
                        <b>{c.scoreStatus === 'PENDING_CV' ? 'Reading CV…' : c.scoreStatus === 'PENDING_REFRESH' ? 'Recalculating…' : 'Older profile-based score'}</b>
                        {' · '}{WHY[c.scoreStatus] || 'Not ranked.'}
                        {c.olderScore != null && <span style={{ color: 'var(--ink-muted)' }}> Older score {c.olderScore}% (not comparable).</span>}
                      </p>
                      <Actions c={c} listingId={id} navigate={navigate} />
                    </div>
                  ))}
                  {unranked.hasMore && <button className="btn btn--outline" disabled={busy === 'unranked'} onClick={() => more('unranked', unranked)}>{busy === 'unranked' ? 'Loading…' : 'Load more'}</button>}
                </>
              )}
            </>
          )}
        </div>
      </div>
    </>
  )
}
