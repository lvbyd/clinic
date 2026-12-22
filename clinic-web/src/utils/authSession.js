export const LOGOUT_SUCCESS_MESSAGE = '已退出登录'
export const LOGIN_EXPIRED_MESSAGE = '登录已失效，请重新登录'

let sessionEpoch = 0

export function getSessionEpoch() {
  return sessionEpoch
}

export function beginAuthenticatedSession() {
  sessionEpoch += 1
  return sessionEpoch
}

export function beginVoluntaryLogout() {
  sessionEpoch += 1
  return sessionEpoch
}

export function isStaleAuthFailure(config = {}) {
  return Number.isInteger(config.authEpoch) && config.authEpoch !== sessionEpoch
}

export function resetAuthSessionState() {
  sessionEpoch = 0
}
