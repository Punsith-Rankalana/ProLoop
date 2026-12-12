import client from './client'

export const createListing = (data) => client.post('/listings', data)

export const getMyListings = () => client.get('/listings/my')

/**
 * One page of open listings, newest first. Filters (track, search words, open/closing time) are applied by the server.
 * Returns { items, nextCursor, hasMore, size }. Pass nextCursor as cursor to load the following page.
 */
export const getOpenListings = ({ sector, q, cursor, size } = {}) =>
  client.get('/listings', { params: { sector: sector || undefined, q: q || undefined, cursor: cursor || undefined, size: size || undefined } })

export const getListing = (id) => client.get(`/listings/${id}`)

export const closeListing = (id) => client.put(`/listings/${id}/close`)

export const getMatches = (id, params = {}) => client.get(`/listings/${id}/matches`, { params })

/** Optional "Fill from description". Returns { draft, fromCache }. Nothing is saved. */
export const extractListingDraft = (data) => client.post('/listings/extract', data)
