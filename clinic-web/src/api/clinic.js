import request from '../utils/request'

export const clinicApi = {
  queue: (params, config = {}) => request.get('/clinic/queue', { params, pageError: true, ...config }),
  queueSummary: (params, config = {}) => request.get('/clinic/queue-summary', { params, ...config }),
  scheduleSummary: (params, config = {}) =>
    request.get('/clinic/my-schedule/summary', { params, pageError: true, ...config }),
  scheduleDay: (params, config = {}) =>
    request.get('/clinic/my-schedule/day', { params, pageError: true, ...config }),
  scheduleDoctors: () => request.get('/clinic/my-schedule/doctors'),
  visit: (regId, config = {}) => request.get(`/clinic/visit/${regId}`, { pageError: true, ...config }),
  start: (regId) => request.post(`/clinic/visit/${regId}/start`),
  supplementStart: (regId) => request.post(`/clinic/visit/${regId}/supplement-start`),
  completionCheck: (regId) => request.get(`/record/${regId}/completion-check`),
  completeVisit: (regId, data) => request.post(`/record/${regId}/complete`, data),
  followUpOptions: (regId) => request.get(`/clinic/visit/${regId}/follow-up-options`),
  arrangeFollowUp: (regId, data) => request.post(`/clinic/visit/${regId}/follow-up`, data),
  reportReminders: (config = {}) => request.get('/clinic/report-reminders', config),
  prescribe: (data) => request.post('/clinic/prescription', data),
  prescription: (id) => request.get(`/clinic/prescription/${id}`),
  prescriptions: (params) => request.get('/clinic/prescription/page', { params }),
  medicines: (keyword) => request.get('/clinic/medicines', { params: { keyword } })
}
