import router, { registerMenuRoutes } from './index'
import { useUserStore } from '../store/user'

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

function safeRedirect(value) {
  return typeof value === 'string' && value.startsWith('/') && !value.startsWith('//')
    ? value
    : null
}

router.beforeEach(async (to) => {
  const store = useUserStore()

  if (to.meta?.publicPortal) {
    if (!store.token) {
      return true
    }
    try {
      if (!store.user) {
        await store.fetchMe()
        registerMenuRoutes(store.menus)
      }
    } catch {
      store.reset()
    }
    return true
  }

  if (to.path === '/login') {
    if (!store.token) {
      return true
    }
    try {
      if (!store.user) {
        await store.fetchMe()
        registerMenuRoutes(store.menus)
      }
      return { path: safeRedirect(to.query.redirect) || store.homePath, replace: true }
    } catch {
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
      await store.fetchMe()
      registerMenuRoutes(store.menus)
    } catch (e) {
      store.reset()
      return { path: '/login' }
    }
    const resolved = router.resolve(target)
    return { path: resolved.name === 'CatchAll' ? '/404' : target, replace: true }
  }

  if (store.isPatient && to.path === '/dashboard') {
    return { path: '/patient/home' }
  }

  if (!routeAllowed(store, to.path)) {
    return { path: '/404' }
  }

  registerMenuRoutes(store.menus)
  if (to.name === 'CatchAll') {
    const resolved = router.resolve(to.fullPath)
    return { path: resolved.name === 'CatchAll' ? '/404' : to.fullPath, replace: true }
  }
  return true
})
