import { defineStore } from 'pinia'
import { toRaw } from 'vue'
import { getMenuTree, getProfile, login, logout } from '../api/auth'
import { getToken, removeToken, setToken } from '../utils/auth'
import router, { resetRoutes, registerRoutes } from '../router'
import { useTagsStore } from './tags'
import { useDictStore } from './dict'

const contexts = new WeakMap()

export const useUserStore = defineStore('user', {
  state: () => ({
    token: getToken(),
    profile: null,
    menus: []
  }),
  getters: {
    permissions: (state) => state.profile?.permissions || [],
    roles: (state) => state.profile?.roles || [],
    nickname: (state) => state.profile?.nickname || state.profile?.username || '用户',
    avatar: (state) => state.profile?.avatar || ''
  },
  actions: {
    async loginByPassword(form) {
      const data = await login(form)
      this.token = data.token
      setToken(data.token)
      await this.loadUserContext()
    },
    async loadUserContext() {
      const token = this.token
      const contextKey = toRaw(this.$state)
      const existing = contexts.get(contextKey)
      if (existing?.token === token) return existing.promise
      const promise = Promise.all([getProfile(), getMenuTree()]).then(([profile, menus]) => {
        if (!token || this.token !== token) throw new Error('会话已变更')
        this.profile = profile
        this.menus = menus || []
        registerRoutes(this.menus)
        const paths = new Set(router.getRoutes().filter((route) => route.meta?.title).map((route) => route.path))
        useTagsStore().visitedViews = useTagsStore().visitedViews.filter((view) => paths.has(view.path))
      }).finally(() => {
        if (contexts.get(contextKey)?.promise === promise) contexts.delete(contextKey)
      })
      contexts.set(contextKey, { token, promise })
      return promise
    },
    async refreshAuthorization() {
      await this.loadUserContext()
      const current = router.currentRoute.value
      const resolved = router.resolve(current.fullPath)
      const permission = resolved.meta.permission
      if (!resolved.meta.title || (permission && !this.permissions.includes(permission))) {
        await router.replace('/profile')
      }
    },
    async logoutCurrent() {
      try {
        await logout()
      } finally {
        this.reset()
      }
    },
    reset() {
      contexts.delete(toRaw(this.$state))
      useTagsStore().removeAll()
      useDictStore().reset()
      this.token = ''
      this.profile = null
      this.menus = []
      removeToken()
      resetRoutes()
    }
  }
})
