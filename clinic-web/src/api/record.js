import request from '../utils/request'

export const recordApi = {
  page: (params) => request.get('/record/archive/page', { params }),
  detail: (recordId) => request.get(`/record/archive/${recordId}`)
}
