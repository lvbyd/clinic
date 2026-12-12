import { defineStore } from 'pinia'
import { login as loginApi, getMe } from '../api/auth'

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
    hasPerm: (state) => (code) => state.permissions.includes(code)
  },
  actions: {
    async login(form) {
      const data = await loginApi(form)
      this.token = data.token
      localStorage.setItem(TOKEN_KEY, data.token)
      this.applyUser(data.user)
    },
    async fetchMe() {
      const user = await getMe()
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
    }
  }
})
