import request from '../utils/request'

export const experienceApi = {
  family: (config = {}) => request.get('/patient/family', { pageError: true, ...config }),
  addFamily: (data) => request.post('/patient/family', data),
  defaultFamily: (id) => request.put(`/patient/family/${id}/default`),
  supplementIdentity: (id, idCard) => request.put(`/patient/family/${id}/identity`, { idCard }),
  removeFamily: (id) => request.delete(`/patient/family/${id}`),
  queue: (id) => request.get(`/patient/registrations/${id}/queue`, { silent: true }),
  checkin: (id) => request.post(`/patient/registrations/${id}/checkin`),
  notifications: (params, config = {}) =>
    request.get('/patient/notifications', { params, pageError: true, ...config }),
  unread: () => request.get('/patient/notifications/unread-count', { silent: true }),
  notificationSummary: () => request.get('/patient/notifications/summary', { silent: true }),
  read: (id) => request.put(`/patient/notifications/${id}/read`),
  readAll: () => request.put('/patient/notifications/read-all'),
  favorites: (config = {}) => request.get('/patient/favorites', { pageError: true, ...config }),
  favorite: (id) => request.post(`/patient/favorites/${id}`),
  unfavorite: (id) => request.delete(`/patient/favorites/${id}`),
  slots: (orderId, date) => request.get(`/patient/exam-orders/${orderId}/slots`, { params: { date } }),
  appoint: (orderId, data) => request.post(`/patient/exam-orders/${orderId}/appoint`, data),
  reschedule: (orderId, data) => request.post(`/patient/exam-orders/${orderId}/reschedule`, data),
  invoice: (id, config = {}) =>
    request.get(`/patient/charges/${id}/invoice`, { pageError: true, ...config }),
  evaluate: (data) => request.post('/patient/evaluations', data),
  triageOptions: (config = {}) =>
    request.get('/patient/triage/options', { pageError: true, ...config }),
  triage: (symptoms) => request.post('/patient/triage', { symptoms }),
  selfExamItems: (config = {}) =>
    request.get('/patient/self-exam/items', { pageError: true, ...config }),
  selfExamOrder: (data) => request.post('/patient/self-exam/orders', data),
  paySelfExam: (id, payType = 2) =>
    request.post(`/patient/exam-orders/${id}/pay`, null, { params: { payType } }),
  consultationDoctors: (config = {}) =>
    request.get('/patient/consultations/doctors', { pageError: true, ...config }),
  consultations: (config = {}) =>
    request.get('/patient/consultations', { pageError: true, ...config }),
  startConsultation: (data) => request.post('/patient/consultations', data),
  consultationMessages: (id, config = {}) =>
    request.get(`/patient/consultations/${id}/messages`, { pageError: true, ...config }),
  consultationMessage: (id, content) => request.post(`/patient/consultations/${id}/messages`, { content }),
  archive: (config = {}) =>
    request.get('/patient/health-archive', { pageError: true, ...config }),
  healthRecords: (type, config = {}) =>
    request.get('/patient/health-records', { params: { type }, pageError: true, ...config }),
  addHealthRecord: (data) => request.post('/patient/health-records', data),
  reminders: (config = {}) =>
    request.get('/patient/medication-reminders', { pageError: true, ...config }),
  saveReminder: (data) => request.post('/patient/medication-reminders', data),
  articles: (config = {}) => request.get('/patient/articles', { pageError: true, ...config }),
  article: (id, config = {}) =>
    request.get(`/patient/articles/${id}`, { pageError: true, ...config }),
  examTrend: (itemCode) => request.get(`/patient/exam-reports/${itemCode}/trend`)
}

export const doctorExperienceApi = {
  queue: (config = {}) => request.get('/doctor/queue', { pageError: true, ...config }),
  callNext: () => request.post('/doctor/queue/next'),
  evaluations: (config = {}) =>
    request.get('/doctor/evaluations', { pageError: true, ...config }),
  consultations: (config = {}) =>
    request.get('/doctor/consultations', { pageError: true, ...config }),
  messages: (id) => request.get(`/doctor/consultations/${id}/messages`),
  reply: (id, content) => request.post(`/doctor/consultations/${id}/reply`, { content }),
  prescribe: (id, data) => request.post(`/doctor/consultations/${id}/prescribe`, data)
}
