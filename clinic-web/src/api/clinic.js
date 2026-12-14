import request from '../utils/request'

export const clinicApi = {
  queue: (params) => request.get('/clinic/queue', { params }),
  visit: (regId) => request.get(`/clinic/visit/${regId}`),
  start: (regId) => request.post(`/clinic/visit/${regId}/start`),
  prescribe: (data) => request.post('/clinic/prescription', data),
  prescription: (id) => request.get(`/clinic/prescription/${id}`),
  prescriptions: (params) => request.get('/clinic/prescription/page', { params }),
  medicines: (keyword) => request.get('/clinic/medicines', { params: { keyword } })
}
