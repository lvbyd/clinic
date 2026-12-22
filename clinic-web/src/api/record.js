import request from '../utils/request'

export const recordApi = {
  page: (params, config = {}) =>
    request.get('/record/archive/page', { params, pageError: true, ...config }),
  detail: (recordId, config = {}) =>
    request.get(`/record/archive/${recordId}`, { pageError: true, ...config })
}
