import { LOGIN_EXPIRED_MESSAGE } from './authSession.js'

const PAGE_FAILURE_KINDS = new Set(['forbidden', 'notFound', 'server', 'network'])
const SAFE_TRACE_ID = /^[A-Za-z0-9_-]{4,64}$/

const MESSAGES = {
  unauthorized: LOGIN_EXPIRED_MESSAGE,
  forbidden: '当前账号无权访问该内容',
  notFound: '请求的内容不存在或已被移除',
  server: '服务器暂时开小差，请稍后重试',
  network: '网络连接异常，请检查网络后重试',
  timeout: '请求超时，请检查网络后重试',
  fallback: '请求未能完成，请稍后重试'
}

const TECHNICAL_PATTERNS = [
  /network\s*error/i,
  /failed\s+to\s+fetch/i,
  /request\s+failed/i,
  /status\s+code/i,
  /\btimeout\b/i,
  /\btimed\s+out\b/i,
  /xmlhttprequest/i,
  /axios/i,
  /econn[a-z]*/i,
  /socket\s+hang\s+up/i,
  /internal\s+server\s+error/i,
  /bad\s+gateway/i,
  /service\s+unavailable/i,
  /gateway\s+timeout/i,
  /sql(exception)?\b/i,
  /stack\s*trace/i,
  /nullpointerexception/i,
  /java\.[a-z]/i,
  /com\.clinic\./i
]

function numeric(value) {
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : 0
}

function text(value) {
  return typeof value === 'string' ? value.trim() : ''
}

function hasChinese(value) {
  return /[\u3400-\u9fff]/.test(value)
}

function isTechnicalMessage(value) {
  const message = text(value)
  if (!message) return false
  if (TECHNICAL_PATTERNS.some(pattern => pattern.test(message))) return true
  return !hasChinese(message) && /[a-z]/i.test(message)
}

function headerValue(headers, name) {
  if (!headers) return ''
  if (typeof headers.get === 'function') return text(headers.get(name))
  const match = Object.keys(headers).find(key => key.toLowerCase() === name.toLowerCase())
  return match ? text(headers[match]) : ''
}

export function normalizeTraceId(value) {
  const candidate = text(value)
  return SAFE_TRACE_ID.test(candidate) ? candidate : ''
}

export function extractTraceId(headers, body) {
  return normalizeTraceId(headerValue(headers, 'x-trace-id'))
    || normalizeTraceId(body?.traceId)
    || normalizeTraceId(body?.errorId)
}

export function generateWebTraceId(now = new Date(), random = Math.random) {
  const pad = value => String(value).padStart(2, '0')
  const stamp = [
    now.getFullYear(),
    pad(now.getMonth() + 1),
    pad(now.getDate()),
    pad(now.getHours()),
    pad(now.getMinutes()),
    pad(now.getSeconds())
  ].join('')
  const suffix = Math.floor(random() * 0xFFFFFF).toString(16).toUpperCase().padStart(6, '0').slice(-6)
  return `WEB-${stamp}-${suffix}`
}

function technicalFallback(rawMessage, isTimeout) {
  if (isTimeout || /\b(timeout|timed\s+out)\b/i.test(rawMessage)) return MESSAGES.timeout
  if (/(network|fetch|request\s+failed|status\s+code|connection|socket)/i.test(rawMessage)) {
    return MESSAGES.network
  }
  return MESSAGES.fallback
}

function classify({ status, code, isNetwork, isTimeout }) {
  if (status === 401 || code === 401) return 'unauthorized'
  if (status === 403 || code === 403) return 'forbidden'
  if (status === 404 || code === 404) return 'notFound'
  if (isTimeout || status === 408 || status === 504) return 'network'
  if (isNetwork || (!status && !code)) return 'network'
  if (status >= 500 || code === 500) return 'server'
  return 'business'
}

export function createApiError({
  status = 0,
  code = 0,
  msg = '',
  traceId = '',
  isNetwork = false,
  isTimeout = false
} = {}) {
  const numericStatus = numeric(status)
  const numericCode = numeric(code)
  const kind = classify({
    status: numericStatus,
    code: numericCode,
    isNetwork,
    isTimeout: isTimeout || numericStatus === 408 || numericStatus === 504
  })
  const rawMessage = text(msg)
  let message
  if (kind === 'unauthorized') {
    message = MESSAGES.unauthorized
  } else if (kind === 'forbidden') {
    message = rawMessage && !isTechnicalMessage(rawMessage) ? rawMessage : MESSAGES.forbidden
  } else if (kind === 'notFound') {
    message = rawMessage && !isTechnicalMessage(rawMessage) ? rawMessage : MESSAGES.notFound
  } else if (kind === 'server') {
    message = MESSAGES.server
  } else if (kind === 'network') {
    message = isTimeout || numericStatus === 408 || numericStatus === 504
      ? MESSAGES.timeout
      : MESSAGES.network
  } else if (!rawMessage) {
    message = MESSAGES.fallback
  } else if (isTechnicalMessage(rawMessage)) {
    message = technicalFallback(rawMessage, isTimeout)
  } else {
    message = rawMessage
  }

  const normalizedTraceId = kind === 'server'
    ? normalizeTraceId(traceId) || generateWebTraceId()
    : normalizeTraceId(traceId)

  const error = new Error(message)
  error.name = 'ApiError'
  error.kind = kind
  error.code = numericCode
  error.status = numericStatus
  error.traceId = normalizedTraceId
  error.userMessage = message
  error.isTechnical = isTechnicalMessage(rawMessage)
  return error
}

export function isPageFailure(error) {
  return PAGE_FAILURE_KINDS.has(error?.kind)
}

export function isUnauthorized(error) {
  return error?.kind === 'unauthorized' || error?.code === 401 || error?.status === 401
}

export function displayErrorMessage(error, { includeTrace = true } = {}) {
  const message = error?.message || MESSAGES.fallback
  if (includeTrace && error?.kind === 'server' && error.traceId) {
    return `${message}（错误编号：${error.traceId}）`
  }
  return message
}

export function sanitizeUserMessage(value, fallback = MESSAGES.fallback) {
  const rawMessage = text(value)
  if (!rawMessage) return fallback
  if (isTechnicalMessage(rawMessage)) return technicalFallback(rawMessage, false)
  return rawMessage
}
