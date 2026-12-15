import request from '../utils/request'

export const pharmacyApi = {
  dispensePage: (params) => request.get('/pharmacy/dispense/page', { params }),
  dispenseDetail: (presId) => request.get(`/pharmacy/dispense/${presId}`),
  dispense: (presId) => request.post(`/pharmacy/dispense/${presId}`),
  stockPage: (params) => request.get('/pharmacy/stock/page', { params }),
  stockSummary: () => request.get('/pharmacy/stock/summary'),
  batches: (medicineId) => request.get(`/pharmacy/stock/${medicineId}/batches`),
  createBatch: (data) => request.post('/pharmacy/stock/batch', data),
  logs: (params) => request.get('/pharmacy/stock/logs', { params })
}
