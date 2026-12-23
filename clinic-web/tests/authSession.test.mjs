import test from 'node:test'
import assert from 'node:assert/strict'
import {
  LOGIN_EXPIRED_MESSAGE,
  LOGOUT_SUCCESS_MESSAGE,
  beginAuthenticatedSession,
  beginVoluntaryLogout,
  getSessionEpoch,
  isStaleAuthFailure,
  isVoluntaryLogout,
  resetAuthSessionState,
  shouldIgnoreAuthFailure,
  shouldSuppressBusinessMessage
} from '../src/utils/authSession.js'

test('voluntary logout invalidates in-flight request epochs', () => {
  resetAuthSessionState()
  beginAuthenticatedSession()
  const inFlightEpoch = getSessionEpoch()
  const inFlightRequest = { authEpoch: inFlightEpoch }

  beginVoluntaryLogout()

  assert.equal(isStaleAuthFailure(inFlightRequest), true)
  assert.equal(isStaleAuthFailure({ authEpoch: getSessionEpoch() }), false)
  assert.equal(isVoluntaryLogout(), true)
  assert.equal(shouldIgnoreAuthFailure({ authEpoch: getSessionEpoch() }), true)
  assert.equal(shouldSuppressBusinessMessage(inFlightRequest), true)
  assert.equal(shouldSuppressBusinessMessage({ authEpoch: getSessionEpoch() }), true)

  beginAuthenticatedSession()

  assert.equal(isVoluntaryLogout(), false)
  assert.equal(shouldIgnoreAuthFailure({ authEpoch: getSessionEpoch() }), false)
  assert.equal(shouldSuppressBusinessMessage(inFlightRequest), true)
  assert.equal(shouldSuppressBusinessMessage({ authEpoch: getSessionEpoch() }), false)
})

test('voluntary logout and passive expiry use distinct user messages', () => {
  assert.equal(LOGOUT_SUCCESS_MESSAGE, '已退出登录')
  assert.equal(LOGIN_EXPIRED_MESSAGE, '登录已失效，请重新登录')
  assert.notEqual(LOGOUT_SUCCESS_MESSAGE, LOGIN_EXPIRED_MESSAGE)
})

test('login failures remain visible during the logout suppression window', () => {
  resetAuthSessionState()
  beginVoluntaryLogout()

  assert.equal(shouldSuppressBusinessMessage({ url: '/auth/login', authEpoch: getSessionEpoch() }), false)
  assert.equal(shouldSuppressBusinessMessage({ url: '/patient/summary', authEpoch: getSessionEpoch() }), true)

  resetAuthSessionState()
})
