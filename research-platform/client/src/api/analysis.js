import request from './request'

export const fetchKnowledgeAnalysis = (params) => request.get('/analysis/knowledge', { params })

export const fetchTypeAnalysis = (params) => request.get('/analysis/types', { params })

export const fetchKeyQuestions = (params) => request.get('/analysis/key-questions', { params })

export const fetchLessonMatches = (params) => request.get('/analysis/lesson-matches', { params })
