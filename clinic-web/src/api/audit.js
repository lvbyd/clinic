import request from '../utils/request'

export const auditApi = {
  page: (params) => request.get('/audit/page', { params })
}
