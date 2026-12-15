import request from '../utils/request'

export const chargeApi = {
  pendingPage: (params) => request.get('/charge/pending/page', { params }),
  collect: (data) => request.post('/charge/collect', data),
  page: (params) => request.get('/charge/page', { params }),
  refund: (id, reason) => request.post(`/charge/${id}/refund`, null, { params: { reason } }),
  refundRequests: (params) => request.get('/refund-request/page', { params }),
  approveRefundRequest: (id, data) => request.post(`/refund-request/${id}/approve`, data),
  rejectRefundRequest: (id, data) => request.post(`/refund-request/${id}/reject`, data),
  today: () => request.get('/charge/today')
}
