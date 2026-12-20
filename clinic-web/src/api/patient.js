import request from '../utils/request'

export const patientApi = {
  profile: () => request.get('/patient/profile'),
  updateProfile: (data) => request.put('/patient/profile', data),
  changePassword: (data) => request.put('/patient/password', data),
  bindExistingProfile: (data) => request.put('/patient/profile/rebind', data),
  summary: () => request.get('/patient/summary'),
  departments: () => request.get('/patient/departments'),
  schedules: (params) => request.get('/patient/schedules', { params }),
  createRegistration: (scheduleId) =>
    request.post('/patient/registrations', null, { params: { scheduleId } }),
  registrations: (params) => request.get('/patient/registrations', { params }),
  cancel: (id, reason) =>
    request.put(`/patient/registrations/${id}/cancel`, null, { params: { reason } }),
  reschedule: (id, scheduleId) =>
    request.post(`/patient/registrations/${id}/reschedule`, null, { params: { scheduleId } }),
  prescriptions: (params) => request.get('/patient/prescriptions', { params }),
  pendingCharges: () => request.get('/patient/pending-charges'),
  pendingRegistrationCharges: () => request.get('/patient/registration-charges'),
  payRegistrationCharge: (id, payType = 2) =>
    request.post(`/patient/registration-charges/${id}/pay`, null, { params: { payType } }),
  pay: (data) => request.post('/patient/pay', data),
  createRefundRequest: (data) => request.post('/patient/refund-requests', data),
  charges: (params) => request.get('/patient/charges', { params })
}
