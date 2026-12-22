import request from '../utils/request'

export const registrationApi = {
  page: (params, config = {}) =>
    request.get('/registration/page', { params, pageError: true, ...config }),
  get: (id) => request.get(`/registration/${id}`),
  create: (data) => request.post('/registration', data),
  cancel: (id, reason) => request.put(`/registration/${id}/cancel`, null, { params: { reason } }),
  searchPatients: (keyword) => request.get('/registration/patients', { params: { keyword } }),
  createPatient: (data) => request.post('/registration/patients', data),
  departments: (config = {}) =>
    request.get('/registration/departments', { pageError: true, ...config }),
  schedules: (params, config = {}) =>
    request.get('/registration/schedules', { params, pageError: true, ...config }),
  summary: (params = {}, config = {}) =>
    request.get('/registration/summary', { params, pageError: true, ...config }),
  checkin: (id) => request.post(`/registration/${id}/checkin`)
}
