import request from './request'

export const fetchDashboardOverview = () => request.get('/dashboard/overview')
