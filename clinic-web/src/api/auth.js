import request from '../utils/request'

export function login(data) {
  return request.post('/auth/login', data)
}

export function register(data) {
  return request.post('/auth/register', data)
}

export function resetPatientPassword(data) {
  return request.post('/auth/patient/reset-password', data)
}

export function changeOwnPassword(data) {
  return request.put('/auth/password', data)
}

export function getMe(config = {}) {
  return request.get('/auth/me', config)
}

export function logout(token) {
  return request.post('/auth/logout', null, {
    silent: true,
    ignoreAuthExpired: true,
    headers: token ? { Authorization: `Bearer ${token}` } : {}
  })
}
