import request from './request'

export const fetchExports = (params) => request.get('/exports', { params })

export const fetchExport = (id) => request.get(`/exports/${id}`)

export const createTeacherExport = (data) => request.post('/exports/teacher', data)

export const createParentExport = (data) => request.post('/exports/parent', data)

export const downloadExport = (id) => request.get(`/exports/${id}/file`, { responseType: 'blob' })
