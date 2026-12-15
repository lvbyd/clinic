import request from '../utils/request'

export const systemApi = {
  userPage: (params) => request.get('/system/user/page', { params }),
  roleList: () => request.get('/system/role/list'),
  updatePassword: (id, data) => request.put(`/system/user/${id}/password`, data),
  updateStatus: (id, data) => request.put(`/system/user/${id}/status`, data)
}
