<template>
  <div class="org-tree-select">
    <el-tree-select v-model="value" v-bind="$attrs" :data="options" node-key="id" :props="{ label: 'orgName', children: 'children' }"
      filterable check-strictly clearable :loading="loading" :render-after-expand="false" placeholder="请选择机构" style="width:100%" />
    <div v-if="error" class="org-select-error" role="alert">机构加载失败<el-button text type="primary" @click="reload">重试</el-button></div>
  </div>
</template>
<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { organizationApi } from '../../api/organization'
import { useLatestTask } from '../../hooks/useLatestTask'
defineOptions({ inheritAttrs: false })
const props = defineProps({ modelValue: [Number, String], data: Array, onlyManageable: Boolean, excludeId: [Number, String], allowRoot: Boolean })
const emit = defineEmits(['update:modelValue'])
const value = computed({ get: () => props.modelValue, set: (v) => emit('update:modelValue', v) })
const nodes = ref([]), error = ref(false), task = useLatestTask(), loading = task.pending
const options = computed(() => {
  function map(items, excluded = false) {
    return items.map((node) => {
      const skip = excluded || String(node.id) === String(props.excludeId)
      return { ...node, disabled: skip || (props.onlyManageable && !node.manageable) || node.status === 0, children: map(node.children || [], skip) }
    })
  }
  const result = map(props.data ?? nodes.value)
  return props.allowRoot ? [{ id: 0, orgName: '无上级（根机构）', children: result }] : result
})
async function reload() {
  error.value = false
  if (props.data) { task.invalidate(); return }
  const loaded = await task.run(() => organizationApi.tree(), (data) => { nodes.value = data || [] })
  if (!loaded && !loading.value) error.value = true
}
onMounted(reload)
watch(() => props.data, reload)
defineExpose({ reload })
</script>
<style scoped>
.org-tree-select{width:100%}.org-select-error{font-size:12px;color:var(--el-color-danger);line-height:1.6}
</style>
