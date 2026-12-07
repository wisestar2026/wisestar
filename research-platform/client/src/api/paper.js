import request from './request'

export const fetchPapers = (params) => request.get('/papers', { params })

export const fetchTemplates = (params) => request.get('/papers/templates', { params })

export const fetchPaper = (id) => request.get(`/papers/${id}`)

export const fetchQuestionBank = (params) => request.get('/papers/question-bank', { params })

export const fetchRemoteBank = (params) => request.get('/papers/remote-bank', { params })

export const createPaper = (data) => request.post('/papers', data)

export const updatePaper = (id, data) => request.put(`/papers/${id}`, data)

export const deletePaper = (id) => request.delete(`/papers/${id}`)

export const addPaperItems = (id, items) => request.post(`/papers/${id}/items`, items)

export const updatePaperItem = (id, itemId, data) => request.put(`/papers/${id}/items/${itemId}`, data)

export const deletePaperItem = (id, itemId) => request.delete(`/papers/${id}/items/${itemId}`)

export const reorderPaperItems = (id, itemIds) => request.post(`/papers/${id}/items/reorder`, { itemIds })

export const previewPaper = (id, view) => request.get(`/papers/${id}/preview`, { params: { view } })

export const savePaperTemplate = (id, templateName) =>
  request.post(`/papers/${id}/save-template`, { templateName })

export const createPaperFromTemplate = (templateId, data) =>
  request.post(`/papers/from-template/${templateId}`, data)
