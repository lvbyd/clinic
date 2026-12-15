import request from '../utils/request'
export const examApi = {
  items: () => request.get('/exam/items'),
  create: (data) => request.post('/exam/order', data),
  pay: (id, data) => request.post(`/exam/order/${id}/pay`, null, { params: data }),
  workbench: (params = {}) => request.get('/exam/workbench', { params }),
  record: (id, data) => request.post(`/exam/order/${id}/result`, data),
  byRegistration: (regId) => request.get(`/exam/registration/${regId}`),
  mine: () => request.get('/exam/patient/mine')
}
