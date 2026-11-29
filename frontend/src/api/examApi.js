import client from './client'

export const createExam = (listingId, data) =>
  client.post(`/exams/listing/${listingId}`, data)

export const getExamForListing = (listingId) =>
  client.get(`/exams/listing/${listingId}`)

export const getExamPreview = (listingId) =>
  client.get(`/exams/listing/${listingId}/preview`)

export const submitAttempt = (examId, answers) =>
  client.post(`/exams/${examId}/attempt`, { answers })

export const getAttempts = (examId) =>
  client.get(`/exams/${examId}/attempts`)

export const getMyAttempts = () =>
  client.get('/exams/my-attempts')

export const getMyAttempt = (examId) =>
  client.get(`/exams/${examId}/my-attempt`)