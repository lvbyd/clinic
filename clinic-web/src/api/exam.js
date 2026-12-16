import request from '../utils/request'
export const examApi = {
  items: () => request.get('/exam/items'),
  create: (data) => request.post('/exam/order', data),
  pay: (id, data) => request.post(`/exam/order/${id}/pay`, null, { params: data }),
  workbench: (params = {}, config = {}) => request.get('/exam/workbench', { params, ...config }),
  pendingForCharge: (params = {}) => request.get('/exam/charge/pending', { params }),
  record: (id, data) => request.post(`/exam/order/${id}/result`, data),
  recordBatch: (id, data) => request.post(`/exam/order/${id}/result/batch`, data),
  byRegistration: (regId) => request.get(`/exam/registration/${regId}`),
  mine: () => request.get('/exam/patient/mine')
  ,paySelf: (id, payType) => request.post(`/patient/exam-orders/${id}/pay`, null, { params: { payType } })
}
