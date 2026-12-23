import axios from 'axios'
import { ElMessage } from 'element-plus'
import { safeRedirect } from './authRedirect'
import {
  createApiError,
  displayErrorMessage,
  extractTraceId,
  isUnauthorized
} from './apiError'
import { navigateToPageError, shouldOpenErrorPage } from './pageError'
import {
  getSessionEpoch,
  isStaleAuthFailure,
  shouldIgnoreAuthFailure,
  shouldSuppressBusinessMessage
} from './authSession'

const TOKEN_KEY = 'clinic_token'
let redirectingToLogin = false

const service = axios.create({
  baseURL: '/api',
  timeout: 15000
})

service.interceptors.request.use((config) => {
  if (config.authEpoch === undefined) {
    config.authEpoch = getSessionEpoch()
  }
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  const selectedPatientId = Number(localStorage.getItem('clinic_selected_patient'))
  const patientScoped = config.url?.startsWith('/patient/')
    || config.url?.startsWith('/exam/patient/')
    || config.url?.startsWith('/record/archive/')
  if (selectedPatientId && patientScoped
    && !config.url.startsWith('/patient/family') && !config.url.startsWith('/patient/profile')) {
    config.params = { ...(config.params || {}), patientId: selectedPatientId }
  }
  return config
})

service.interceptors.response.use(
  (response) => {
    if (isStaleAuthFailure(response.config || {})) {
      const staleError = createApiError({
        status: response.status,
        msg: '请求已随登录状态变更取消'
      })
      return Promise.reject(staleError)
    }
    const body = response.data
    if (body && typeof body.code === 'number') {
      if (body.code === 0) {
        return body.data
      }
      const apiError = createApiError({
        status: response.status,
        code: body.code,
        msg: body.msg,
        traceId: extractTraceId(response.headers, body)
      })
      return rejectRequest(apiError, response.config || {})
    }
    return body
  },
  (error) => {
    const response = error.response
    const body = response?.data || {}
    const apiError = createApiError({
      status: response?.status,
      code: body.code,
      msg: body.msg || body.message,
      traceId: extractTraceId(response?.headers, body),
      isNetwork: !response,
      isTimeout: error.code === 'ECONNABORTED' || error.code === 'ETIMEDOUT'
    })
    return rejectRequest(apiError, error.config || {})
  }
)

function rejectRequest(apiError, config) {
  if (shouldSuppressBusinessMessage(config)) {
    return Promise.reject(apiError)
  }
  if (isUnauthorized(apiError)) {
    if (shouldIgnoreAuthFailure(config)) {
      return Promise.reject(apiError)
    }
    redirectToLogin()
    return Promise.reject(apiError)
  }

  const isPublicRequest = String(config.url || '').startsWith('/public/')
  const suppressMessage = Boolean(config.silent)
    || String(apiError.message).includes('请先修改初始密码')
  const openErrorPage = shouldOpenErrorPage(apiError, config)

  if (openErrorPage) {
    navigateToPageError(apiError)
  } else if (!isPublicRequest && !suppressMessage) {
    ElMessage.error(displayErrorMessage(apiError))
  }
  return Promise.reject(apiError)
}

export function redirectToLogin() {
  localStorage.removeItem(TOKEN_KEY)
  if (redirectingToLogin || window.location.pathname === '/login') return
  redirectingToLogin = true
  const current = `${window.location.pathname}${window.location.search}${window.location.hash}`
  const redirect = safeRedirect(current)
  const params = new URLSearchParams({ reason: 'expired' })
  if (redirect) params.set('redirect', redirect)
  window.location.replace(`/login?${params.toString()}`)
}

export default service
