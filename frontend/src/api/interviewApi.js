import client from './client'

export const scheduleInterview = (data) => client.post('/interviews', data)

export const getMyInterviews = () => client.get('/interviews/my')

export const getCompanyInterviews = () => client.get('/interviews/company')

export const getListingInterviews = (listingId) =>
  client.get(`/interviews/listing/${listingId}`)

export const rescheduleInterview = (id, data) =>
  client.put(`/interviews/${id}/reschedule`, data)

export const cancelInterview = (id) => client.put(`/interviews/${id}/cancel`)

export const completeInterview = (id) => client.put(`/interviews/${id}/complete`)
