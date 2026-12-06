import request from './request'

export const fetchResources = (params) => request.get('/resources', { params })

export const fetchResource = (id) => request.get(`/resources/${id}`)

export const createResource = (data) => request.post('/resources', data)

export const updateResource = (id, data) => request.put(`/resources/${id}`, data)

export const deleteResource = (id) => request.delete(`/resources/${id}`)
