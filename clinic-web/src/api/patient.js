import request from '../utils/request'

export const patientApi = {
  profile: (config = {}) => request.get('/patient/profile', { pageError: true, ...config }),
  updateProfile: (data) => request.put('/patient/profile', data),
  changePassword: (data) => request.put('/patient/password', data),
  bindExistingProfile: (data) => request.put('/patient/profile/rebind', data),
  summary: (config = {}) => request.get('/patient/summary', { pageError: true, ...config }),
  departments: (config = {}) => request.get('/patient/departments', { pageError: true, ...config }),
  schedules: (params, config = {}) =>
    request.get('/patient/schedules', { params, pageError: true, ...config }),
  createRegistration: (scheduleId) =>
    request.post('/patient/registrations', null, { params: { scheduleId } }),
  registrations: (params, config = {}) =>
    request.get('/patient/registrations', { params, pageError: true, ...config }),
  cancel: (id, reason) =>
    request.put(`/patient/registrations/${id}/cancel`, null, { params: { reason } }),
  reschedule: (id, scheduleId) =>
    request.post(`/patient/registrations/${id}/reschedule`, null, { params: { scheduleId } }),
  prescriptions: (params, config = {}) =>
    request.get('/patient/prescriptions', { params, pageError: true, ...config }),
  pendingCharges: (config = {}) =>
    request.get('/patient/pending-charges', { pageError: true, ...config }),
  pendingUnified: (params, config = {}) =>
    request.get('/patient/pending-charges/unified', { params, pageError: true, ...config }),
  pendingRegistrationCharges: (config = {}) =>
    request.get('/patient/registration-charges', { pageError: true, ...config }),
  payRegistrationCharge: (id, payType = 2) =>
    request.post(`/patient/registration-charges/${id}/pay`, null, { params: { payType } }),
  pay: (data) => request.post('/patient/pay', data),
  createRefundRequest: (data) => request.post('/patient/refund-requests', data),
  charges: (params, config = {}) =>
    request.get('/patient/charges', { params, pageError: true, ...config })
}
