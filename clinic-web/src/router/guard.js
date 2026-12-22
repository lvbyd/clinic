import router, { registerMenuRoutes } from './index'
import { useUserStore } from '../store/user'
import { resolvePostAuthLocation } from '../utils/authRedirect'
import { isPageFailure, isUnauthorized } from '../utils/apiError'
import { buildErrorLocation, navigateToPageError } from '../utils/pageError'

const ROUTE_ACCESS = [
  { prefix: '/clinic/queue', permissions: ['clinic:view'] },
  { prefix: '/clinic/visit/', permissions: ['clinic:view'] },
  { prefix: '/clinic/patients/', permissions: ['record:view'] },
  { prefix: '/clinic/records/', permissions: ['record:view'] },
  { prefix: '/doctor/care', permissions: ['clinic:view'] },
  { prefix: '/exam/workbench', permissions: ['exam:execute'] },
  { prefix: '/pharmacy/dispense', permissions: ['pharmacy:view'] },
  { prefix: '/pharmacy/stock', permissions: ['stock:view'] },
  { prefix: '/charge', permissions: ['charge:view'] },
  { prefix: '/registration', permissions: ['reg:view'] },
  { prefix: '/schedule', permissions: ['schedule:view'] },
  { prefix: '/report', permissions: ['report:view'] },
  { prefix: '/audit', permissions: ['audit:view'] },
  { prefix: '/hospital', permissions: ['hospital:view'] },
  { prefix: '/basic/patient', permissions: ['basic:view', 'record:view'] },
  { prefix: '/basic/', permissions: ['basic:view'] },
  { prefix: '/system', permissions: ['system:view'] }
]

function routeAllowed(store, path) {
  const rule = ROUTE_ACCESS.find(item => path === item.prefix.replace(/\/$/, '')
    || path.startsWith(item.prefix))
  return !rule || rule.permissions.some(permission => store.hasPerm(permission))
}

function isKnownProtectedPath(path) {
  return ROUTE_ACCESS.some(item => path === item.prefix.replace(/\/$/, '')
    || path.startsWith(item.prefix))
}

router.beforeEach(async (to) => {
  const store = useUserStore()

  // 错误页必须自包含，不能再因占位数据或权限判断触发第二次跳转。
  if (to.meta?.errorPage) {
    return true
  }

  // 未登录访问真正不存在的地址时直接展示 404；已知受保护地址仍先要求登录。
  if (to.name === 'CatchAll' && !store.token && !isKnownProtectedPath(to.path)) {
    return true
  }

  if (to.meta?.publicPortal) {
    if (!store.token) {
      return true
    }
    try {
      const rootLanding = to.path === '/' && !to.hash
      if (rootLanding || !store.user) {
        await store.fetchMe({ silent: true, pageError: false, ignoreAuthExpired: true })
        registerMenuRoutes(store.menus)
      }
      if (rootLanding) {
        return { path: store.homePath, replace: true }
      }
    } catch (error) {
      if (isUnauthorized(error)) {
        store.reset()
      }
    }
    return true
  }

  if (to.path === '/login') {
    if (!store.token) {
      return true
    }
    try {
      if (!store.user) {
        await store.fetchMe({ silent: true, pageError: false })
        registerMenuRoutes(store.menus)
      }
      return resolvePostAuthLocation(router, to.query.redirect, store.homePath)
    } catch (error) {
      if (isPageFailure(error)) {
        await navigateToPageError(error, { from: '/login' })
        return false
      }
      store.reset()
      return true
    }
  }

  if (to.path === '/register') {
    return true
  }

  if (!store.token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  if (!store.user) {
    const target = to.fullPath
    try {
      await store.fetchMe({ silent: true, pageError: false })
      registerMenuRoutes(store.menus)
    } catch (error) {
      if (isUnauthorized(error)) {
        store.reset()
        return { path: '/login', query: { redirect: target } }
      }
      if (isPageFailure(error)) {
        await navigateToPageError(error, { from: target })
        return false
      }
      store.reset()
      return { path: '/login', query: { redirect: target } }
    }
  }

  if (store.isPatient && to.path === '/dashboard') {
    return { path: '/patient/home' }
  }

  if (!routeAllowed(store, to.path)) {
    return buildErrorLocation({ kind: 'forbidden' }, { from: to.fullPath })
  }

  registerMenuRoutes(store.menus)
  if (to.name === 'CatchAll') {
    return resolvePostAuthLocation(router, to.fullPath, '/404')
  }
  return true
})
