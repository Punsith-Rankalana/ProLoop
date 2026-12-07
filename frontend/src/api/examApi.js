import client from './client'

export const createExam = (listingId, data) =>
  client.post(`/exams/listing/${listingId}`, data)

export const getExamForListing = (listingId) =>
  client.get(`/exams/listing/${listingId}`)

export const getExamPreview = (listingId) =>
  client.get(`/exams/listing/${listingId}/preview`)

export const submitAttempt = (examId, answers, textAnswers) =>
  client.post(`/exams/${examId}/attempt`, { answers, textAnswers })

export const getAttempts = (examId) =>
  client.get(`/exams/${examId}/attempts`)

export const getMyAttempts = () =>
  client.get('/exams/my-attempts')

export const getMyAttempt = (examId) =>
  client.get(`/exams/${examId}/my-attempt`)

export const assignExam = (listingId, applicationIds) =>
  client.post(`/exams/listing/${listingId}/assignments`, { applicationIds })

export const getExamAssignments = (listingId) =>
  client.get(`/exams/listing/${listingId}/assignments`)

export const getListingAttempts = (listingId) =>
  client.get(`/exams/listing/${listingId}/attempts`)

// ── Drafts: AI-assisted or hand-edited, approved before they can be assigned ──
export const generateExamDraft = (data) => client.post('/exams/drafts/generate', data)
export const listExamDrafts = (listingId) => client.get('/exams/drafts', { params: { listingId } })
export const getExamDraft = (id) => client.get(`/exams/drafts/${id}`)
export const updateExamDraft = (id, data) => client.put(`/exams/drafts/${id}`, data)
export const regenerateDraftQuestion = (id, index, instruction) =>
  client.post(`/exams/drafts/${id}/questions/${index}/regenerate`, { instruction })
export const approveExamDraft = (id) => client.post(`/exams/drafts/${id}/approve`)
export const duplicateExamToDraft = (examId, listingId) =>
  client.post(`/exams/drafts/from-exam/${examId}`, null, { params: { listingId } })

/** Recruiter marks written answers: scores = [{ questionIndex, points, comment }] */
export const reviewAttempt = (attemptId, scores) => client.put(`/exams/attempts/${attemptId}/review`, { scores })
