import client from './client'

export const getMyProfile = () => client.get('/profile/me')

export const updateSeekerProfile = (data) => client.put('/profile/seeker', data)

export const updateCompanyProfile = (data) => client.put('/profile/company', data)

export const uploadCv = (file) => {
  const form = new FormData()
  form.append('file', file)
  return client.post('/profile/seeker/cv', form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  })
}
