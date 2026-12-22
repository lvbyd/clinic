import request from '../utils/request'

export const hospitalApi = {
  portal: (config = {}) => request.get('/patient/hospital', { pageError: true, ...config }),
  info: (config = {}) => request.get('/hospital/info', { pageError: true, ...config }),
  updateInfo: (data) => request.put('/hospital/info', data),
  announcements: (params, config = {}) =>
    request.get('/hospital/announcements/page', { params, pageError: true, ...config }),
  createAnnouncement: (data) => request.post('/hospital/announcements', data),
  updateAnnouncement: (id, data) => request.put(`/hospital/announcements/${id}`, data),
  deleteAnnouncement: (id) => request.delete(`/hospital/announcements/${id}`)
}
