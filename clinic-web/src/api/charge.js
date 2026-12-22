import request from '../utils/request'

export const chargeApi = {
  pendingPage: (params, config = {}) =>
    request.get('/charge/pending/page', { params, pageError: true, ...config }),
  pendingUnified: (params, config = {}) =>
    request.get('/charge/pending/unified', { params, pageError: true, ...config }),
  pendingRegistrations: (params = {}, config = {}) =>
    request.get('/charge/pending-registrations', { params, pageError: true, ...config }),
  collectRegistration: (id, payType = 1) =>
    request.post(`/charge/registration-charges/${id}/pay`, null, { params: { payType } }),
  collect: (data) => request.post('/charge/collect', data),
  page: (params, config = {}) => request.get('/charge/page', { params, pageError: true, ...config }),
  refund: (id, reason) => request.post(`/charge/${id}/refund`, null, { params: { reason } }),
  refundRequests: (params, config = {}) =>
    request.get('/refund-request/page', { params, pageError: true, ...config }),
  approveRefundRequest: (id, data) => request.post(`/refund-request/${id}/approve`, data),
  rejectRefundRequest: (id, data) => request.post(`/refund-request/${id}/reject`, data),
  today: () => request.get('/charge/today')
}
