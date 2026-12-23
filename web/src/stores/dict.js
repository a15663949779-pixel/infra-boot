import { defineStore } from 'pinia'
import { toRaw } from 'vue'
import { dictDataApi } from '../api/system'

const requests = new WeakMap()
function pendingFor(store) {
  // Pinia devtools can supply a different action proxy on every invocation.
  const key = toRaw(store.$state)
  if (!requests.has(key)) requests.set(key, new Map())
  return requests.get(key)
}

export const useDictStore = defineStore('dict', {
  state: () => ({ cache: {}, revisions: {}, version: 0 }),
  actions: {
    async getDict(dictType) {
      if (Object.hasOwn(this.cache, dictType)) return this.cache[dictType]
      const pending = pendingFor(this)
      if (pending.has(dictType)) return pending.get(dictType)
      const request = dictDataApi.getByType(dictType).then((data) => {
        if (pending.get(dictType) === request) this.cache[dictType] = data || []
        return data || []
      }).finally(() => {
        if (pending.get(dictType) === request) pending.delete(dictType)
      })
      pending.set(dictType, request)
      return request
    },
    removeDict(dictType) {
      delete this.cache[dictType]
      pendingFor(this).delete(dictType)
      this.revisions[dictType] = (this.revisions[dictType] || 0) + 1
    },
    reset() {
      pendingFor(this).clear()
      this.cache = {}
      this.revisions = {}
      this.version++
    }
  }
})
