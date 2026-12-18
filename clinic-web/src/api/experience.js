import request from '../utils/request'

export const experienceApi = {
  family: (config = {}) => request.get('/patient/family', config),
  addFamily: (data) => request.post('/patient/family', data),
  defaultFamily: (id) => request.put(`/patient/family/${id}/default`),
  removeFamily: (id) => request.delete(`/patient/family/${id}`),
  card: () => request.get('/patient/card'),
  queue: (id) => request.get(`/patient/registrations/${id}/queue`, { silent: true }),
  checkin: (id) => request.post(`/patient/registrations/${id}/checkin`),
  notifications: (params) => request.get('/patient/notifications', { params }),
  unread: () => request.get('/patient/notifications/unread-count', { silent: true }),
  notificationSummary: () => request.get('/patient/notifications/summary', { silent: true }),
  read: (id) => request.put(`/patient/notifications/${id}/read`),
  readAll: () => request.put('/patient/notifications/read-all'),
  favorites: (config = {}) => request.get('/patient/favorites', config),
  favorite: (id) => request.post(`/patient/favorites/${id}`),
  unfavorite: (id) => request.delete(`/patient/favorites/${id}`),
  slots: (orderId, date) => request.get(`/patient/exam-orders/${orderId}/slots`, { params: { date } }),
  appoint: (orderId, data) => request.post(`/patient/exam-orders/${orderId}/appoint`, data),
  reschedule: (orderId, data) => request.post(`/patient/exam-orders/${orderId}/reschedule`, data),
  invoice: (id) => request.get(`/patient/charges/${id}/invoice`),
  evaluate: (data) => request.post('/patient/evaluations', data),
  triageOptions: () => request.get('/patient/triage/options'),
  triage: (symptoms) => request.post('/patient/triage', { symptoms }),
  selfExamItems: () => request.get('/patient/self-exam/items'),
  selfExamOrder: (data) => request.post('/patient/self-exam/orders', data),
  paySelfExam: (id, payType = 2) =>
    request.post(`/patient/exam-orders/${id}/pay`, null, { params: { payType } }),
  consultationDoctors: () => request.get('/patient/consultations/doctors'),
  consultations: () => request.get('/patient/consultations'),
  startConsultation: (data) => request.post('/patient/consultations', data),
  consultationMessages: (id) => request.get(`/patient/consultations/${id}/messages`),
  consultationMessage: (id, content) => request.post(`/patient/consultations/${id}/messages`, { content }),
  archive: () => request.get('/patient/health-archive'),
  healthRecords: (type) => request.get('/patient/health-records', { params: { type } }),
  addHealthRecord: (data) => request.post('/patient/health-records', data),
  reminders: () => request.get('/patient/medication-reminders'),
  saveReminder: (data) => request.post('/patient/medication-reminders', data),
  articles: () => request.get('/patient/articles'),
  article: (id) => request.get(`/patient/articles/${id}`),
  examTrend: (itemCode) => request.get(`/patient/exam-reports/${itemCode}/trend`)
}

export const doctorExperienceApi = {
  queue: () => request.get('/doctor/queue'),
  callNext: () => request.post('/doctor/queue/next'),
  evaluations: () => request.get('/doctor/evaluations'),
  consultations: () => request.get('/doctor/consultations'),
  messages: (id) => request.get(`/doctor/consultations/${id}/messages`),
  reply: (id, content) => request.post(`/doctor/consultations/${id}/reply`, { content }),
  prescribe: (id, data) => request.post(`/doctor/consultations/${id}/prescribe`, data)
}
