import request from '../utils/request'

export const reportApi = {
  overview: (config = {}) => request.get('/report/overview', { pageError: true, ...config }),
  visitTrend: (days = 7, config = {}) =>
    request.get('/report/visits/trend', { params: { days }, pageError: true, ...config }),
  revenue: (days = 7, config = {}) =>
    request.get('/report/revenue', { params: { days }, pageError: true, ...config }),
  dept: (days = 30, config = {}) =>
    request.get('/report/dept', { params: { days }, pageError: true, ...config }),
  medicineTop: (days = 30, limit = 10, config = {}) =>
    request.get('/report/medicine-top', { params: { days, limit }, pageError: true, ...config }),
  slotHeat: (days = 7, config = {}) =>
    request.get('/report/slot-heat', { params: { days }, pageError: true, ...config }),
  satisfaction: (config = {}) => request.get('/report/satisfaction', { pageError: true, ...config })
}
