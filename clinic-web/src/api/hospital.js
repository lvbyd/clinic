import request from '../utils/request'

export const hospitalApi = {
  portal: () => request.get('/patient/hospital'),
  info: () => request.get('/hospital/info'),
  updateInfo: (data) => request.put('/hospital/info', data),
  announcements: (params) => request.get('/hospital/announcements/page', { params }),
  createAnnouncement: (data) => request.post('/hospital/announcements', data),
  updateAnnouncement: (id, data) => request.put(`/hospital/announcements/${id}`, data),
  deleteAnnouncement: (id) => request.delete(`/hospital/announcements/${id}`)
}
