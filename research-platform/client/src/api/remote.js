import request from './request'

export const fetchRemoteSubjects = () => request.get('/remote/subjects')

export const fetchRemoteChapters = (params) => request.get('/remote/chapters', { params })

export const fetchRemoteSections = (params) => request.get('/remote/sections', { params })

export const fetchRemoteKnowledgePoints = (params) => request.get('/remote/knowledge-points', { params })
