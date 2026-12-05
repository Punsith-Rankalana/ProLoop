import client from './client'

/**
 * Ranked vacancies for the signed-in seeker. No AI is involved.
 * params: { sector, employmentType, workMode, category, remoteOnly, partTimeOnly, page, size }
 * Returns { topMatch, items, page, size, totalItems, hasMore, shortlistReachedCap, notes, emptyState }.
 */
export const getVacancyMatches = (params = {}) => client.get('/matching/vacancies', { params })
