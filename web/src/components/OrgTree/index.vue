<template>
  <div class="org-tree" v-loading="loading">
    <div class="org-tree-heading"><span>{{ title }}</span><el-button :icon="Refresh" text circle aria-label="刷新机构树" @click="reload" /></div>
    <el-input v-model="keyword" clearable :prefix-icon="Search" placeholder="搜索机构名称或编码" aria-label="搜索机构" />
    <el-button v-if="showAll" class="org-tree-all" :type="!modelValue ? 'primary' : 'default'" text @click="selectAll">全部机构</el-button>
    <el-alert v-if="error" title="机构树加载失败" type="error" :closable="false"><el-button text @click="reload">重新加载</el-button></el-alert>
    <el-tree v-else ref="tree" :data="nodes" node-key="id" highlight-current default-expand-all :expand-on-click-node="false"
      :current-node-key="modelValue" :props="{ label: 'orgName', children: 'children', disabled: isDisabled }"
      :filter-node-method="filterNode" :show-checkbox="showCheckbox" :check-strictly="checkStrictly" :default-checked-keys="checkedKeys"
      @node-click="select" @check="checked">
      <template #default="{ data }"><slot :node="data"><span class="org-tree-node" :class="{ muted: data.status === 0 || isDisabled(data) }"><el-icon><OfficeBuilding /></el-icon><span>{{ data.orgName }}</span><small v-if="data.status === 0">停用</small></span></slot></template>
    </el-tree>
    <el-empty v-if="!loading && !error && !nodes.length" description="暂无可见机构" :image-size="64" />
  </div>
</template>
<script setup>
import { nextTick, onMounted, onScopeDispose, ref, watch } from 'vue'
import { Search, Refresh, OfficeBuilding } from '@element-plus/icons-vue'
import { organizationApi } from '../../api/organization'
const props = defineProps({ modelValue: [Number, String], data: Array, title: { type: String, default: '组织架构' }, showAll: { type: Boolean, default: true }, onlyManageable: Boolean, disabledIds: { type: Array, default: () => [] }, showCheckbox: Boolean, checkStrictly: Boolean, checkedKeys: { type: Array, default: () => [] } })
const emit = defineEmits(['update:modelValue', 'select', 'loaded', 'update:checkedKeys', 'check'])
const nodes = ref([]), loading = ref(false), error = ref(false), keyword = ref(''), tree = ref()
let sequence = 0
onScopeDispose(() => { sequence++ })
const isDisabled = (node) => props.disabledIds.some((id) => String(id) === String(node.id)) || (props.onlyManageable && !node.manageable)
const filterNode = (value, data) => !value || `${data.orgName} ${data.orgCode}`.toLowerCase().includes(value.toLowerCase())
function select(node) { if (isDisabled(node)) { tree.value?.setCurrentKey(props.modelValue); return }; emit('update:modelValue', node.id); emit('select', node) }
function selectAll() { emit('update:modelValue', null); emit('select', null); tree.value?.setCurrentKey(null) }
function checked(node, state) { emit('update:checkedKeys', state.checkedKeys); emit('check', node, state) }
async function reload() {
  const current = ++sequence
  loading.value = true; error.value = false
  try { const data = props.data ?? await organizationApi.tree(); if (current !== sequence) return; nodes.value = data || []; emit('loaded', data); await nextTick(); tree.value?.filter(keyword.value); tree.value?.setCurrentKey(props.modelValue) }
  catch { if (current === sequence) error.value = true }
  finally { if (current === sequence) loading.value = false }
}
watch(keyword, (value) => tree.value?.filter(value))
watch(() => props.modelValue, (value) => tree.value?.setCurrentKey(value))
watch(() => props.data, reload)
watch(() => props.checkedKeys, (value) => tree.value?.setCheckedKeys(value))
onMounted(reload)
defineExpose({ reload, nodes, setCurrentKey: (key) => tree.value?.setCurrentKey(key), getCheckedKeys: () => tree.value?.getCheckedKeys() || [] })
</script>
<style scoped>
.org-tree{min-height:160px}.org-tree-heading{display:flex;align-items:center;justify-content:space-between;font-weight:600;margin-bottom:12px}.org-tree-all{margin:12px 0 6px;width:100%;justify-content:flex-start}.org-tree-node{display:flex;align-items:center;gap:8px;min-width:0}.org-tree-node>span{overflow:hidden;text-overflow:ellipsis}.org-tree-node small{font-size:11px;color:var(--el-text-color-secondary)}.muted{color:var(--el-text-color-secondary)}:deep(.el-tree){background:transparent;margin-top:10px}:deep(.el-tree-node__content){height:38px;border-radius:8px;margin:3px 0}:deep(.el-tree-node.is-current>.el-tree-node__content){background:var(--el-color-primary-light-9);color:var(--el-color-primary)}
</style>
