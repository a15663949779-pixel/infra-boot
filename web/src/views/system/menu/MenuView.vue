<template>
  <div class="page">
    <div class="page-title">
      <div>
        <span>System</span>
        <h1>菜单管理</h1>
      </div>
      <el-button v-if="can('system:menu:add')" type="primary" :icon="Plus" @click="openCreate" round>新增菜单</el-button>
    </div>

    <section class="content-section">
      <el-table v-loading="loading" :data="menuTree" row-key="id" default-expand-all :row-class-name="rowClassName">
        <el-table-column prop="menuName" label="菜单名称" min-width="180" />
        <el-table-column prop="path" label="路由路径" min-width="150" show-overflow-tooltip />
        <el-table-column prop="component" label="组件路径" min-width="180" show-overflow-tooltip />
        <el-table-column prop="perms" label="权限标识" min-width="210" show-overflow-tooltip />
        <el-table-column prop="menuType" label="类型" width="100">
          <template #default="{ row }">
            <dict-tag :options="dicts.sys_menu_type" :value="row.menuType" />
          </template>
        </el-table-column>
        <el-table-column prop="visible" label="显示" width="90">
          <template #default="{ row }">
            <dict-tag :options="dicts.sys_show_hide" :value="row.visible" />
          </template>
        </el-table-column>
        <el-table-column prop="sort" label="排序" width="90" />
        <el-table-column label="操作" fixed="right" width="170">
          <template #default="{ row }">
            <el-button v-if="can('system:menu:edit')" link type="primary" @click="openEdit(row)">
              <el-icon><Edit /></el-icon>编辑
            </el-button>
            <el-button v-if="can('system:menu:delete')" link type="danger" @click="remove(row)">
              <el-icon><Delete /></el-icon>删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="700px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
        <el-form-item label="上级菜单">
          <el-tree-select
            v-model="form.parentId"
            :data="parentOptions"
            node-key="id"
            check-strictly
            default-expand-all
            :props="{ label: 'menuName', children: 'children' }"
          />
        </el-form-item>
        <el-form-item label="菜单类型">
          <el-radio-group v-model="form.menuType">
            <el-radio-button v-for="item in dicts.sys_menu_type" :key="item.value" :label="Number(item.value)">
              {{ item.label }}
            </el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="菜单名称" prop="menuName">
          <el-input v-model.trim="form.menuName" placeholder="请输入菜单名称" />
        </el-form-item>
        <el-form-item label="路由路径">
          <el-input v-model.trim="form.path" placeholder="如 /system 或 user" :disabled="form.id === 1" />
        </el-form-item>
        <el-form-item label="组件路径">
          <el-input v-model.trim="form.component" placeholder="如 system/user/index" :disabled="form.id === 1" />
        </el-form-item>
        <el-form-item label="权限标识">
          <el-input v-model.trim="form.perms" placeholder="如 system:user:list" />
        </el-form-item>
        <el-form-item label="图标">
          <el-input v-model.trim="form.icon" placeholder="如 setting、user" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sort" :min="0" :max="999" />
        </el-form-item>
        <el-form-item label="状态">
          <el-switch v-model="form.status" :active-value="1" :inactive-value="0" />
        </el-form-item>
        <el-form-item label="显示">
          <el-switch v-model="form.visible" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false" round>取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit" round>保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus, Edit, Delete } from '@element-plus/icons-vue'
import { menuApi } from '../../../api/system'
import { buildTreeFromFlat } from '../../../utils/menu'
import { useUserStore } from '../../../stores/user'
import { useLatestTask } from '../../../hooks/useLatestTask'
import { usePermission } from '../../../hooks/usePermission'
import { confirmAction } from '../../../utils/confirm'
import { useDict } from '../../../hooks/useDict'
import DictTag from '../../../components/DictTag/index.vue'

const dicts = useDict('sys_menu_type', 'sys_show_hide')

const userStore = useUserStore()
const listTask = useLatestTask()
const detailTask = useLatestTask()
const loading = listTask.pending
const can = usePermission()
const saving = ref(false)
const dialogVisible = ref(false)
const menus = ref([])
const formRef = ref()
const form = reactive(defaultForm())
const menuTree = computed(() => buildTreeFromFlat(menus.value))
const levelMap = computed(() => {
  const map = new Map()
  function walk(nodes, level) {
    for (const node of nodes) {
      map.set(node.id, level)
      if (node.children?.length) walk(node.children, level + 1)
    }
  }
  walk(menuTree.value, 0)
  return map
})
const dialogTitle = computed(() => (form.id ? '编辑菜单' : '新增菜单'))
const parentOptions = computed(() => {
  function options(nodes, ancestorDisabled = false) {
    return nodes.map((node) => {
      const disabled = ancestorDisabled || node.id === form.id || node.menuType === 2
      return { ...node, disabled, children: options(node.children || [], disabled) }
    })
  }
  return [{ id: 0, menuName: '根目录', children: options(menuTree.value) }]
})

const rules = {
  menuName: [{ required: true, message: '请输入菜单名称', trigger: 'blur' }]
}

function defaultForm() {
  return {
    id: null,
    parentId: 0,
    menuName: '',
    path: '',
    component: '',
    perms: '',
    icon: '',
    menuType: 0,
    visible: 1,
    sort: 0,
    status: 1
  }
}

function assignForm(data) {
  Object.assign(form, defaultForm(), data)
}

async function loadData() {
  return listTask.run(() => menuApi.list(), (data) => { menus.value = data || [] })
}

function openCreate() {
  detailTask.invalidate()
  assignForm(defaultForm())
  dialogVisible.value = true
}

async function openEdit(row) {
  await detailTask.run(() => menuApi.detail(row.id), (detail) => {
    assignForm(detail)
    dialogVisible.value = true
  })
}

async function submit() {
  if (saving.value || !await formRef.value.validate().catch(() => false)) return
  saving.value = true
  try {
    const payload = { ...form }
    if (payload.id) {
      await menuApi.update(payload)
    } else {
      await menuApi.create(payload)
    }
    ElMessage.success('保存成功')
    dialogVisible.value = false
    await loadData()
    await userStore.refreshAuthorization()
  } finally {
    saving.value = false
  }
}

async function remove(row) {
  if (!await confirmAction(`确认删除菜单「${row.menuName}」？`)) return
  await menuApi.remove(row.id)
  ElMessage.success('删除成功')
  await loadData()
  await userStore.refreshAuthorization()
}

function rowClassName({ row }) {
  const level = levelMap.value.get(row.id) ?? 0
  return `menu-level-${level}`
}

onMounted(loadData)
</script>

<style scoped>
:deep(.menu-level-0 > td) {
  background-color: var(--tree-level-0-bg) !important;
  font-weight: 600;
}

:deep(.menu-level-1 > td) {
  background-color: var(--tree-level-1-bg) !important;
}

:deep(.menu-level-2 > td) {
  background-color: var(--tree-level-2-bg) !important;
}

:deep(.menu-level-3 > td) {
  background-color: var(--tree-level-3-bg) !important;
}
</style>
