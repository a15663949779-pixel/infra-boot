import { reactive, watch } from 'vue'
import { useDictStore } from '../stores/dict'

export function useDict(...types) {
  const dictStore = useDictStore()
  const result = reactive({})
  types.forEach((type) => {
    result[type] = []
    watch(() => [dictStore.version, dictStore.revisions[type]], async (_, __, onCleanup) => {
      let current = true
      onCleanup(() => { current = false })
      try {
        const data = await dictStore.getDict(type)
        if (current) result[type] = data.map((item) => ({
          label: item.dictLabel,
          value: item.dictValue,
          elTagType: item.listClass || 'default',
          raw: item
        }))
      } catch {
        if (current) result[type] = []
      }
    }, { immediate: true })
  })
  return result
}
