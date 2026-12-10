import { defineStore } from 'pinia'
import { authApi } from '@/api'
import { TOKEN_KEY } from '@/api/http'

export const useUserStore = defineStore('user', {
  state: () => ({
    token: localStorage.getItem(TOKEN_KEY) || '',
    profile: null
  }),
  getters: {
    isLogin: (state) => !!state.token,
    nickname: (state) => (state.profile ? state.profile.nickName : ''),
    avatar: (state) => (state.profile && state.profile.icon) || '/imgs/icons/default-icon.png'
  },
  actions: {
    setToken(token) {
      this.token = token
      localStorage.setItem(TOKEN_KEY, token)
    },
    async fetchMe(force = false) {
      if (!this.token) return null
      if (this.profile && !force) return this.profile
      try {
        this.profile = await authApi.me()
        return this.profile
      } catch (e) {
        this.clear()
        return null
      }
    },
    async logout() {
      try {
        await authApi.logout()
      } catch (e) {
        /* 忽略登出接口异常，本地照常清理 */
      }
      this.clear()
    },
    clear() {
      this.token = ''
      this.profile = null
      localStorage.removeItem(TOKEN_KEY)
    }
  }
})
