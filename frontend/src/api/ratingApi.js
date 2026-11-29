import client from './client'

export const rateSeeker = (data) => client.post('/ratings', data)

export const getSeekerRatings = (seekerId) => client.get(`/ratings/seeker/${seekerId}`)

export const getMyRatings = () => client.get('/ratings/my')