import request from '../utils/request'

export const auditApi = {
  page: (params, config = {}) => request.get('/audit/page', { params, pageError: true, ...config })
}
