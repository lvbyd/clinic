import request from '../utils/request'
export const examApi = {
  items: (config = {}) => request.get('/exam/items', { pageError: true, ...config }),
  create: (data) => request.post('/exam/order', data),
  pay: (id, data) => request.post(`/exam/order/${id}/pay`, null, { params: data }),
  workbench: (params = {}, config = {}) =>
    request.get('/exam/workbench', { params, pageError: true, ...config }),
  pendingForCharge: (params = {}, config = {}) =>
    request.get('/exam/charge/pending', { params, pageError: true, ...config }),
  record: (id, data) => request.post(`/exam/order/${id}/result`, data),
  recordBatch: (id, data) => request.post(`/exam/order/${id}/result/batch`, data),
  byRegistration: (regId, config = {}) =>
    request.get(`/exam/registration/${regId}`, { pageError: true, ...config }),
  mine: (config = {}) => request.get('/exam/patient/mine', { pageError: true, ...config })
  ,paySelf: (id, payType) => request.post(`/patient/exam-orders/${id}/pay`, null, { params: { payType } })
}
