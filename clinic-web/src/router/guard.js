import router, { registerMenuRoutes } from './index'
import { useUserStore } from '../store/user'

router.beforeEach(async (to) => {
  const store = useUserStore()

  if (to.path === '/login') {
    return store.token ? { path: store.homePath } : true
  }

  if (to.path === '/register') {
    return true
  }

  if (!store.token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  if (!store.user) {
    try {
      await store.fetchMe()
      registerMenuRoutes(store.menus)
    } catch (e) {
      store.reset()
      return { path: '/login' }
    }
    return { path: to.fullPath, replace: true }
  }

  if (store.isPatient && to.path === '/dashboard') {
    return { path: '/patient/home' }
  }

  if (to.path === '/schedule' && !store.hasPerm('schedule:view')) {
    return { path: '/404' }
  }

  registerMenuRoutes(store.menus)
  return true
})
