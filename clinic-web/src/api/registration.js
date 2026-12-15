import request from '../utils/request'

export const registrationApi = {
  page: (params, config = {}) => request.get('/registration/page', { params, ...config }),
  get: (id) => request.get(`/registration/${id}`),
  create: (data) => request.post('/registration', data),
  cancel: (id, reason) => request.put(`/registration/${id}/cancel`, null, { params: { reason } }),
  searchPatients: (keyword) => request.get('/registration/patients', { params: { keyword } }),
  createPatient: (data) => request.post('/registration/patients', data),
  departments: () => request.get('/registration/departments'),
  schedules: (params) => request.get('/registration/schedules', { params }),
  summary: () => request.get('/registration/summary')
}
