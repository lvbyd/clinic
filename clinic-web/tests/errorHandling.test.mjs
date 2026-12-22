import test from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import {
  createApiError,
  displayErrorMessage,
  isPageFailure,
  sanitizeUserMessage
} from '../src/utils/apiError.js'
import {
  buildErrorLocation,
  navigateToPageError,
  registerPageErrorNavigator,
  resetPageErrorState,
  shouldOpenErrorPage
} from '../src/utils/pageError.js'

test('HTTP and network failures are translated into friendly Chinese messages', () => {
  const server = createApiError({
    status: 500,
    msg: 'java.sql.SQLException: SELECT password FROM sys_user',
    traceId: 'ERR-20261222120000-ABC123'
  })
  const network = createApiError({ isNetwork: true, msg: 'Network Error' })
  const timeout = createApiError({ isNetwork: true, isTimeout: true, msg: 'timeout of 15000ms exceeded' })
  const forbidden = createApiError({ status: 403, msg: 'Access Denied' })
  const notFound = createApiError({ status: 404, msg: 'Not Found' })

  assert.equal(server.message, '服务器暂时开小差，请稍后重试')
  assert.equal(server.traceId, 'ERR-20261222120000-ABC123')
  assert.equal(displayErrorMessage(server), '服务器暂时开小差，请稍后重试（错误编号：ERR-20261222120000-ABC123）')
  assert.equal(network.message, '网络连接异常，请检查网络后重试')
  assert.equal(timeout.message, '请求超时，请检查网络后重试')
  assert.equal(forbidden.kind, 'forbidden')
  assert.equal(notFound.kind, 'notFound')
  for (const error of [server, network, timeout, forbidden, notFound]) {
    assert.doesNotMatch(error.message, /SQL|Network Error|timeout|Access Denied|Not Found/i)
  }
})

test('backend business messages stay unchanged while English technical messages are hidden', () => {
  const business = createApiError({
    status: 200,
    code: 409,
    msg: '挂号已过期，请重新挂号'
  })
  const technical = createApiError({
    status: 200,
    code: 409,
    msg: 'Request failed with status code 500'
  })
  const scopedForbidden = createApiError({
    status: 200,
    code: 403,
    msg: '只有该挂号的接诊医生可以执行此操作'
  })

  assert.equal(business.message, '挂号已过期，请重新挂号')
  assert.equal(scopedForbidden.message, '只有该挂号的接诊医生可以执行此操作')
  assert.equal(isPageFailure(business), false)
  assert.equal(technical.message, '网络连接异常，请检查网络后重试')
  assert.equal(isPageFailure(technical), false)
  assert.equal(sanitizeUserMessage('java.lang.NullPointerException'), '请求未能完成，请稍后重试')
})

test('error routes map consistently and never carry unsafe redirects', () => {
  assert.deepEqual(
    buildErrorLocation(
      createApiError({ status: 500, traceId: 'ERR-20261222120000-ABC123' }),
      { from: '/clinic/queue?tab=today' }
    ),
    {
      path: '/error/500',
      query: {
        from: '/clinic/queue?tab=today',
        trace: 'ERR-20261222120000-ABC123'
      }
    }
  )
  assert.deepEqual(
    buildErrorLocation(createApiError({ status: 403 }), { from: 'https://evil.example/path' }),
    { path: '/error/403' }
  )
})

test('only eligible non-public page loads open the full-page error view', () => {
  const server = createApiError({ status: 500 })
  const business = createApiError({ status: 409, msg: '挂号状态已变化，请刷新后重试' })

  assert.equal(shouldOpenErrorPage(server, { url: '/patient/home', pageError: true }), true)
  assert.equal(shouldOpenErrorPage(server, { url: '/public/hospital', pageError: true }), false)
  assert.equal(shouldOpenErrorPage(server, { url: '/patient/home', pageError: true, silent: true }), false)
  assert.equal(shouldOpenErrorPage(business, { url: '/patient/home', pageError: true }), false)
  assert.equal(shouldOpenErrorPage(server, { url: '/patient/home' }), false)
})

test('concurrent page failures only trigger one replacement navigation', async () => {
  resetPageErrorState()
  const calls = []
  registerPageErrorNavigator({
    currentPath: () => '/patient/home',
    replace: async location => {
      calls.push(location)
    }
  })
  const error = createApiError({
    isNetwork: true,
    msg: 'Network Error'
  })

  const results = await Promise.all([
    navigateToPageError(error),
    navigateToPageError(error),
    navigateToPageError(error)
  ])

  assert.deepEqual(results, [true, false, false])
  assert.equal(calls.length, 1)
  assert.deepEqual(calls[0], {
    path: '/error/network',
    query: { from: '/patient/home' }
  })
  resetPageErrorState()
})

test('offline shell worker never intercepts API or patient data requests', async () => {
  const worker = await readFile(new URL('../public/sw.js', import.meta.url), 'utf8')

  assert.match(worker, /url\.origin !== self\.location\.origin \|\| url\.pathname\.startsWith\('\/api\/'\)\) return/)
  assert.match(worker, /cache\.match\(request, \{ ignoreVary: true \}\)/)
  assert.match(worker, /cache\.match\('\/index\.html'\)/)
})
