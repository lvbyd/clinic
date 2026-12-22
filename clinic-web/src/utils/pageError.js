import { isPageFailure, normalizeTraceId } from './apiError.js'
import { safeRedirect } from './authRedirect.js'

const ERROR_PATHS = {
  forbidden: '/error/403',
  notFound: '/404',
  server: '/error/500',
  network: '/error/network'
}

let navigator = null
let navigating = false
let lastSignature = ''
let lastAt = 0

export function registerPageErrorNavigator(nextNavigator) {
  navigator = nextNavigator
}

export function isErrorLocation(path) {
  const value = typeof path === 'string' ? path : ''
  return value === '/404' || value.startsWith('/error/')
}

export function shouldOpenErrorPage(error, config = {}) {
  const isPublicRequest = String(config.url || '').startsWith('/public/')
  const suppressed = Boolean(config.silent)
    || String(error?.message || '').includes('请先修改初始密码')
  return !isPublicRequest
    && !suppressed
    && config.pageError === true
    && isPageFailure(error)
}

export function buildErrorLocation(error, { from = '' } = {}) {
  const path = ERROR_PATHS[error?.kind] || ERROR_PATHS.network
  const query = {}
  const source = safeRedirect(from)
  if (source && !isErrorLocation(source)) query.from = source
  if (error?.kind === 'server') {
    const traceId = normalizeTraceId(error.traceId)
    if (traceId) query.trace = traceId
  }
  return Object.keys(query).length ? { path, query } : { path }
}

export async function navigateToPageError(error, { from = '' } = {}) {
  if (!navigator || !isPageFailure(error)) return false
  const current = navigator.currentPath?.() || ''
  if (isErrorLocation(current)) return false

  const signature = `${error.kind}:${error.traceId || ''}`
  const now = Date.now()
  if (navigating || (signature === lastSignature && now - lastAt < 1500)) return false

  navigating = true
  lastSignature = signature
  lastAt = now
  try {
    await navigator.replace(buildErrorLocation(error, { from: from || current }))
    return true
  } catch {
    return false
  } finally {
    navigating = false
  }
}

export function resetPageErrorState() {
  navigating = false
  lastSignature = ''
  lastAt = 0
  navigator = null
}
