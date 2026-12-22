import { defineStore } from 'pinia'
import { login as loginApi, logout as logoutApi, register as registerApi, getMe } from '../api/auth'
import { beginAuthenticatedSession, beginVoluntaryLogout } from '../utils/authSession'

const TOKEN_KEY = 'clinic_token'

export const useUserStore = defineStore('user', {
  state: () => ({
    token: localStorage.getItem(TOKEN_KEY) || '',
    user: null,
    menus: [],
    permissions: []
  }),
  getters: {
    displayName: (state) => state.user?.realName || state.user?.username || '',
    roleName: (state) => state.user?.roleName || '',
    isPatient: (state) => state.user?.roleCode === 'patient',
    hasPerm: (state) => (code) => state.permissions.includes(code),
    homePath: (state) => (state.user?.roleCode === 'patient' ? '/patient/home' : '/dashboard')
  },
  actions: {
    async login(form) {
      const data = await loginApi(form)
      this.token = data.token
      localStorage.setItem(TOKEN_KEY, data.token)
      this.applyUser(data.user)
      beginAuthenticatedSession()
    },
    async register(form) {
      const data = await registerApi(form)
      this.token = data.token
      localStorage.setItem(TOKEN_KEY, data.token)
      this.applyUser(data.user)
      beginAuthenticatedSession()
    },
    async fetchMe(config = {}) {
      const user = await getMe(config)
      this.applyUser(user)
    },
    applyUser(user) {
      this.user = user
      this.menus = user?.menus || []
      this.permissions = user?.permissions || []
    },
    reset() {
      this.token = ''
      this.user = null
      this.menus = []
      this.permissions = []
      localStorage.removeItem(TOKEN_KEY)
    },
    logout() {
      const token = this.token || localStorage.getItem(TOKEN_KEY) || ''
      beginVoluntaryLogout()
      this.reset()
      if (token) {
        logoutApi(token).catch(() => {
          // 主动退出以本地状态清除为准，退出接口失败不能反向触发登录失效流程。
        })
      }
    }
  }
})
