import client from './client'

export const applyToListing = (data) => client.post('/applications', data)

export const getMyApplications = () => client.get('/applications/my')

export const checkApplied = (listingId) => client.get(`/applications/check/${listingId}`)

export const getListingApplications = (listingId) =>
  client.get(`/applications/listing/${listingId}`)

export const updateApplicationStatus = (id, status) =>
  client.put(`/applications/${id}/status`, { status })