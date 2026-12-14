import request from '../utils/request'

export const patientApi = {
  profile: () => request.get('/patient/profile'),
  updateProfile: (data) => request.put('/patient/profile', data),
  summary: () => request.get('/patient/summary'),
  departments: () => request.get('/patient/departments'),
  schedules: (params) => request.get('/patient/schedules', { params }),
  createRegistration: (scheduleId) =>
    request.post('/patient/registrations', null, { params: { scheduleId } }),
  registrations: (params) => request.get('/patient/registrations', { params }),
  cancel: (id, reason) =>
    request.put(`/patient/registrations/${id}/cancel`, null, { params: { reason } }),
  prescriptions: (params) => request.get('/patient/prescriptions', { params }),
  pendingCharges: () => request.get('/patient/pending-charges'),
  pay: (data) => request.post('/patient/pay', data),
  charges: (params) => request.get('/patient/charges', { params })
}
