export function safeRedirect(value) {
  const target = Array.isArray(value) ? value[0] : value
  if (typeof target !== 'string') return null
  const trimmed = target.trim()
  if (!trimmed.startsWith('/') || trimmed.startsWith('//') || trimmed.startsWith('/\\')) {
    return null
  }
  return trimmed
}

export function authSwitchLocation(path, redirect) {
  const target = safeRedirect(redirect)
  return target ? { path, query: { redirect: target } } : { path }
}

/**
 * 将 redirect 当作完整站内地址解析后再返回路 location 对象。
 * 直接把 `/patient/booking?deptId=...` 放进 route location 的 path 字段会丢失 query，
 * 因而这里必须先通过 router.resolve 拆出 path、query 和 hash。
 */
export function resolvePostAuthLocation(router, redirect, fallback = '/', { replace = true } = {}) {
  const target = safeRedirect(redirect) || safeRedirect(fallback) || '/'
  const resolved = router.resolve(target)
  if (!resolved.matched.length || resolved.name === 'CatchAll') {
    return { path: '/404', replace }
  }
  return {
    path: resolved.path,
    query: resolved.query,
    hash: resolved.hash,
    replace
  }
}
