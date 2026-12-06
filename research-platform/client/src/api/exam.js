import request from './request'

export const fetchExams = (params) => request.get('/exams', { params })

export const fetchExam = (id) => request.get(`/exams/${id}`)

export const createExam = (data) => request.post('/exams', data)

export const updateExam = (id, data) => request.put(`/exams/${id}`, data)

export const deleteExam = (id) => request.delete(`/exams/${id}`)

export const addExamQuestion = (paperId, data) => request.post(`/exams/${paperId}/items`, data)

export const updateExamQuestion = (questionId, data) => request.put(`/exams/items/${questionId}`, data)

export const deleteExamQuestion = (questionId) => request.delete(`/exams/items/${questionId}`)

export const submitExam = (id) => request.post(`/exams/${id}/submit`)

export const reviewExam = (id, data) => request.post(`/exams/${id}/review`, data)

export const bindExamPlan = (id, planId) => request.post(`/exams/${id}/bind-plan`, { planId })

export const fetchExamLogs = (id) => request.get(`/exams/${id}/logs`)
