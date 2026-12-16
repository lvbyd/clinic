import request from '../utils/request'

export const reportApi = {
  overview: () => request.get('/report/overview'),
  visitTrend: (days = 7) => request.get('/report/visits/trend', { params: { days } }),
  revenue: (days = 7) => request.get('/report/revenue', { params: { days } }),
  dept: (days = 30) => request.get('/report/dept', { params: { days } }),
  medicineTop: (days = 30, limit = 10) =>
    request.get('/report/medicine-top', { params: { days, limit } }),
  slotHeat: (days = 7) => request.get('/report/slot-heat', { params: { days } }),
  satisfaction: () => request.get('/report/satisfaction')
}
