import request from '../utils/request'

export const scheduleApi = {
  page: (params, config = {}) =>
    request.get('/schedule/page', { params, pageError: true, ...config }),
  get: (id) => request.get(`/schedule/${id}`),
  doctors: () => request.get('/schedule/doctors'),
  available: (params) => request.get('/schedule/available', { params }),
  create: (data) => request.post('/schedule', data),
  batch: (data) => request.post('/schedule/batch', data),
  update: (id, data) => request.put(`/schedule/${id}`, data),
  changeStatus: (id, status) => request.put(`/schedule/${id}/status`, null, { params: { status } }),
  remove: (id) => request.delete(`/schedule/${id}`)
}
