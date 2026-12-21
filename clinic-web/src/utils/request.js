import axios from 'axios'
import { ElMessage } from 'element-plus'
import { safeRedirect } from './authRedirect'

const TOKEN_KEY = 'clinic_token'

const service = axios.create({
  baseURL: '/api',
  timeout: 15000
})

service.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  const selectedPatientId = Number(localStorage.getItem('clinic_selected_patient'))
  if (selectedPatientId && config.url?.startsWith('/patient/')
    && !config.url.startsWith('/patient/family') && !config.url.startsWith('/patient/profile')) {
    config.params = { ...(config.params || {}), patientId: selectedPatientId }
  }
  return config
})

service.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && typeof body.code === 'number') {
      if (body.code === 0) {
        return body.data
      }
      if (body.code === 401) {
        redirectToLogin()
      }
      // 400/403/409 是明确的客户端/业务反馈，只展示后端给用户看的那句文案。
      // 500 及未知异常才由全局兜底信息表示服务端故障。
      const message = body.msg || '请求失败'
      if (!response.config?.silent && !String(message).includes('请先修改初始密码')) {
        ElMessage.error(message)
      }
      return Promise.reject(new Error(message))
    }
    return body
  },
  (error) => {
    if (error.response && error.response.status === 401) {
      redirectToLogin()
    }
    const msg = error.response?.data?.msg || error.message || '网络异常'
    if (!error.config?.silent) {
      ElMessage.error(msg)
    }
    return Promise.reject(new Error(msg))
  }
)

function redirectToLogin() {
  localStorage.removeItem(TOKEN_KEY)
  if (window.location.pathname === '/login') return
  const current = `${window.location.pathname}${window.location.search}${window.location.hash}`
  const redirect = safeRedirect(current)
  window.location.replace(redirect
    ? `/login?redirect=${encodeURIComponent(redirect)}`
    : '/login')
}

export default service
