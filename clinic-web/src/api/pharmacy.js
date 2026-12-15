import request from '../utils/request'

export const pharmacyApi = {
  dispensePage: (params, config = {}) => request.get('/pharmacy/dispense/page', { params, ...config }),
  dispenseDetail: (presId) => request.get(`/pharmacy/dispense/${presId}`),
  dispense: (presId) => request.post(`/pharmacy/dispense/${presId}`),
  stockPage: (params, config = {}) => request.get('/pharmacy/stock/page', { params, ...config }),
  stockSummary: () => request.get('/pharmacy/stock/summary'),
  trace: (batchNo) => request.get('/pharmacy/dispense/trace', { params: { batchNo } }),
  batches: (medicineId) => request.get(`/pharmacy/stock/${medicineId}/batches`),
  createBatch: (data) => request.post('/pharmacy/stock/batch', data),
  logs: (params) => request.get('/pharmacy/stock/logs', { params })
}
