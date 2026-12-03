import client from './client'

export const createListing = (data) => client.post('/listings', data)

export const getMyListings = () => client.get('/listings/my')

export const getOpenListings = (sector) =>
  client.get('/listings', { params: sector ? { sector } : {} })

export const getListing = (id) => client.get(`/listings/${id}`)

export const closeListing = (id) => client.put(`/listings/${id}/close`)

export const getMatches = (id, params = {}) => client.get(`/listings/${id}/matches`, { params })

/** Optional "Fill from description". Returns { draft, fromCache }. Nothing is saved. */
export const extractListingDraft = (data) => client.post('/listings/extract', data)
