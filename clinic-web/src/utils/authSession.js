export const LOGOUT_SUCCESS_MESSAGE = '已退出登录'
export const LOGIN_EXPIRED_MESSAGE = '登录已失效，请重新登录'

let sessionEpoch = 0
let voluntaryLogout = false
let voluntaryLogoutTimer = null

export function getSessionEpoch() {
  return sessionEpoch
}

export function beginAuthenticatedSession() {
  clearTimeout(voluntaryLogoutTimer)
  voluntaryLogoutTimer = null
  voluntaryLogout = false
  sessionEpoch += 1
  return sessionEpoch
}

export function beginVoluntaryLogout() {
  clearTimeout(voluntaryLogoutTimer)
  voluntaryLogout = true
  sessionEpoch += 1
  voluntaryLogoutTimer = setTimeout(() => {
    voluntaryLogout = false
    voluntaryLogoutTimer = null
  }, 3000)
  return sessionEpoch
}

export function isStaleAuthFailure(config = {}) {
  return Number.isInteger(config.authEpoch) && config.authEpoch !== sessionEpoch
}

export function isVoluntaryLogout() {
  return voluntaryLogout
}

export function shouldIgnoreAuthFailure(config = {}) {
  return Boolean(config.ignoreAuthExpired)
    || isStaleAuthFailure(config)
    || (voluntaryLogout && !isLoginRequest(config))
}

export function shouldSuppressBusinessMessage(config = {}) {
  return isStaleAuthFailure(config) || (voluntaryLogout && !isLoginRequest(config))
}

function isLoginRequest(config = {}) {
  return /(?:^|\/)auth\/(?:login|register)(?:\?|$)/.test(String(config.url || ''))
}

export function resetAuthSessionState() {
  clearTimeout(voluntaryLogoutTimer)
  voluntaryLogoutTimer = null
  voluntaryLogout = false
  sessionEpoch = 0
}
