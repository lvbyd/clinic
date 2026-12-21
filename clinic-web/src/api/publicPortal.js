import request from '../utils/request'

export const publicPortalApi = {
  hospital: (config = {}) => request.get('/public/hospital', { silent: true, ...config }),
  departments: (config = {}) => request.get('/public/departments', { silent: true, ...config }),
  doctors: (config = {}) => request.get('/public/doctors', { silent: true, ...config }),
  articles: (config = {}) => request.get('/public/articles', { silent: true, ...config }),
  article: (id, config = {}) => request.get(`/public/articles/${id}`, { silent: true, ...config })
}
