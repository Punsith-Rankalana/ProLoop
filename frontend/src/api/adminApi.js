import client from './client'

export const getAdminStats    = ()           => client.get('/admin/stats')
export const getAdminUsers    = ()           => client.get('/admin/users')
export const changeUserRole   = (id, role)   => client.put(`/admin/users/${id}/role`, { role })
export const deleteUser       = (id)         => client.delete(`/admin/users/${id}`)
export const getAdminListings = ()           => client.get('/admin/listings')
export const deleteListing    = (id)         => client.delete(`/admin/listings/${id}`)
