import request from '../utils/request'

export const chargeApi = {
  pendingPage: (params) => request.get('/charge/pending/page', { params }),
  collect: (data) => request.post('/charge/collect', data),
  page: (params) => request.get('/charge/page', { params }),
  refund: (id, reason) => request.post(`/charge/${id}/refund`, null, { params: { reason } }),
  today: () => request.get('/charge/today')
}
