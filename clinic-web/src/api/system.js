import request from '../utils/request'

export const systemApi = {
  userPage: (params) => request.get('/system/user/page', { params }),
  createUser: (data) => request.post('/system/user', data),
  employeeOptions: (roleCode) => request.get('/system/employee/options', { params: { roleCode } }),
  suggestUsername: (roleCode) => request.get('/system/user/suggest-username', { params: { roleCode } }),
  disableCheck: (id) => request.get(`/system/user/${id}/disable-check`),
  roleList: () => request.get('/system/role/list'),
  permissionList: () => request.get('/system/permission/list'),
  rolePermissionIds: (id) => request.get(`/system/role/${id}/permissions`),
  saveRolePermissions: (id, data) => request.put(`/system/role/${id}/permissions`, data),
  updateUserRole: (id, data) => request.put(`/system/user/${id}/role`, data),
  updatePassword: (id, data) => request.put(`/system/user/${id}/password`, data),
  updateStatus: (id, data) => request.put(`/system/user/${id}/status`, data)
}
