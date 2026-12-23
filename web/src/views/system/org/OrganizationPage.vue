<template>
  <div class="page">
    <div class="page-title"><div><span>Organization</span><h1>{{ posts ? '岗位职称' : '机构管理' }}</h1><p class="org-intro">{{ posts ? '定义机构职称，配置岗位角色与职责分工' : '维护组织架构，管理人员任职与主职关系' }}</p></div>
      <el-button v-if="can('add')" type="primary" :icon="Plus" round @click="openCreate">{{ kind === 'member' ? '新增任职' : kind === 'post' ? '新增岗位' : '新增机构' }}</el-button>
    </div>
    <div class="org-layout">
      <aside class="content-section org-sidebar"><OrgTree ref="treeRef" v-model="selected" @select="selectOrg" @loaded="treeData = $event" /></aside>
      <section class="content-section org-main">
        <div class="org-context"><el-icon><OfficeBuilding /></el-icon><strong>{{ selectedNode?.orgName || '全部机构' }}</strong><span>{{ kind === 'member' ? '人员任职' : kind === 'post' ? '岗位目录' : '机构目录' }}</span></div>
        <el-tabs v-if="!posts" v-model="kind" @tab-change="changeKind"><el-tab-pane label="机构列表" name="org" /><el-tab-pane v-if="has('system:org:member:list')" label="人员任职" name="member" /></el-tabs>
        <el-form inline :model="query" class="org-filters" @submit.prevent="search">
          <el-form-item><el-input v-model.trim="query.keyword" clearable :prefix-icon="Search" :placeholder="kind === 'member' ? '搜索人员或岗位' : '搜索名称'" /></el-form-item>
          <el-form-item><el-select v-model="query.type" placeholder="全部类型" clearable style="width:130px"><el-option v-for="d in typeOptions" :key="d.value" :label="d.label" :value="d.value" /></el-select></el-form-item>
          <el-form-item><el-select v-model="query.status" placeholder="全部状态" clearable style="width:120px"><el-option v-for="d in dicts.sys_normal_disable" :key="d.value" :label="d.label" :value="Number(d.value)" /></el-select></el-form-item>
          <el-form-item><el-checkbox v-model="query.includeDescendants" @change="search">包含下级</el-checkbox></el-form-item>
          <el-form-item><el-button type="primary" round @click="search">查询</el-button><el-button :icon="Refresh" round @click="reset">重置</el-button></el-form-item>
        </el-form>
        <el-table v-loading="loading" :data="rows" row-key="id" empty-text="暂无记录，可选择机构后新增">
          <el-table-column :label="kind === 'member' ? '任职人员' : kind === 'post' ? '岗位名称' : '机构名称'" min-width="190">
            <template #default="{ row }"><div class="org-name-cell"><span class="org-avatar">{{ displayName(row)?.slice(0, 1) }}</span><div><strong>{{ displayName(row) }}</strong><small>{{ kind === 'member' ? row.username : row.orgCode || row.postCode }}</small></div></div></template>
          </el-table-column>
          <el-table-column v-if="kind !== 'org'" prop="orgName" label="所属机构" min-width="150" show-overflow-tooltip />
          <el-table-column v-else prop="parentName" label="上级机构" min-width="150"><template #default="{ row }">{{ row.parentName || '根机构' }}</template></el-table-column>
          <el-table-column v-if="kind === 'member'" prop="postName" label="岗位职称" min-width="150" />
          <el-table-column label="类型" width="115"><template #default="{ row }"><DictTag :options="typeOptions" :value="row.orgType || row.postType || row.appointmentType" /></template></el-table-column>
          <el-table-column v-if="kind === 'member'" label="主职" width="80"><template #default="{ row }"><el-tag v-if="row.isPrimary" type="success" effect="plain" round>主职</el-tag><span v-else class="org-muted">兼任</span></template></el-table-column>
          <el-table-column v-if="kind === 'post'" prop="memberCount" label="任职人数" width="100" />
          <el-table-column label="状态" width="90"><template #default="{ row }"><DictTag :options="dicts.sys_normal_disable" :value="row.status" /></template></el-table-column>
          <el-table-column label="操作" fixed="right" width="140"><template #default="{ row }"><el-button v-if="can('edit') && manageable(row)" type="primary" link @click="openEdit(row)">编辑</el-button><el-button v-if="can('remove') && manageable(row)" type="danger" link @click="remove(row)">删除</el-button></template></el-table-column>
        </el-table>
        <Pagination v-model:pageNum="query.pageNum" v-model:pageSize="query.pageSize" :total="total" @pagination="load" />
      </section>
    </div>
    <el-dialog v-model="visible" :title="`${form.id ? '编辑' : '新增'}${kind === 'org' ? '机构' : kind === 'post' ? '岗位职称' : '人员任职'}`" width="640px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
        <template v-if="kind === 'org'"><el-form-item label="上级机构" prop="parentId"><OrgTreeSelect v-model="form.parentId" :data="treeData" only-manageable :exclude-id="form.id" :allow-root="canAll" /></el-form-item></template>
        <el-form-item v-else label="所属机构" prop="orgId"><OrgTreeSelect v-model="form.orgId" :data="treeData" only-manageable @update:model-value="orgChanged" /></el-form-item>
        <template v-if="kind !== 'member'">
          <el-form-item :label="kind === 'org' ? '机构名称' : '岗位名称'" prop="name"><el-input v-model.trim="form.name" maxlength="100" show-word-limit /></el-form-item>
          <el-form-item label="唯一编码" prop="code"><el-input v-model.trim="form.code" maxlength="64" placeholder="如 TECH、TECH_LEADER" /></el-form-item>
        </template>
        <template v-else>
          <el-form-item label="任职人员" prop="userId"><el-select v-model="form.userId" :disabled="!!form.id" filterable remote :remote-method="searchUsers" :loading="usersLoading" placeholder="输入姓名或用户名" style="width:100%"><el-option v-for="u in userOptions" :key="u.id" :label="`${u.name} (${u.username})`" :value="u.id" /><template #footer><el-button v-if="userOptions.length < userTotal" text :loading="usersLoading" @click="moreUsers">加载更多人员</el-button><span v-else class="org-muted">共 {{ userTotal }} 人</span></template></el-select></el-form-item>
          <el-form-item label="岗位职称" prop="postId"><el-select v-model="form.postId" filterable remote :remote-method="searchPosts" :loading="postsLoading" :disabled="!form.orgId" placeholder="请选择所属机构的岗位" style="width:100%"><el-option v-for="p in postOptions" :key="p.id" :label="p.postName" :value="p.id" /><template #footer><el-button v-if="postOptions.length < postTotal" text :loading="postsLoading" @click="morePosts">加载更多岗位</el-button></template></el-select></el-form-item>
          <el-form-item label="主职"><el-switch v-model="form.primary" :disabled="form.status === 0" /><span class="org-form-hint">主职唯一，切换后自动更新原主职</span></el-form-item>
        </template>
        <el-form-item :label="kind === 'member' ? '任职类型' : kind === 'post' ? '岗位类别' : '机构类型'" prop="type"><el-select v-model="form.type" style="width:100%"><el-option v-for="d in typeOptions" :key="d.value" :label="d.label" :value="d.value" /></el-select></el-form-item>
        <el-form-item v-if="kind === 'post'" label="关联角色"><el-select v-model="form.roleIds" multiple filterable placeholder="选择岗位继承的角色" style="width:100%"><el-option v-for="r in roleOptions" :key="r.id" :label="r.name" :value="r.id" /></el-select><div class="org-form-note">有效任职人员获得这些角色；机构或任职停用后，岗位授权随之失效。</div></el-form-item>
        <template v-if="kind === 'org'"><el-form-item label="联系电话" prop="phone"><el-input v-model.trim="form.phone" maxlength="32" /></el-form-item><el-form-item label="联系邮箱" prop="email"><el-input v-model.trim="form.email" maxlength="128" /></el-form-item></template>
        <el-form-item v-if="kind !== 'member'" label="显示顺序"><el-input-number v-model="form.sort" :min="0" :max="9999" /></el-form-item>
        <el-form-item label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item v-if="kind !== 'member'" label="备注"><el-input v-model="form.remark" type="textarea" :rows="3" maxlength="500" show-word-limit /></el-form-item>
      </el-form>
      <template #footer><el-button round @click="visible = false">取消</el-button><el-button type="primary" :loading="saving" round @click="save">保存</el-button></template>
    </el-dialog>
  </div>
</template>
<script setup>
import { computed, onMounted, onScopeDispose, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Search, Refresh, OfficeBuilding } from '@element-plus/icons-vue'
import { organizationApi as api } from '../../../api/organization'
import OrgTree from '../../../components/OrgTree/index.vue'
import OrgTreeSelect from '../../../components/OrgTreeSelect/index.vue'
import Pagination from '../../../components/Pagination/index.vue'
import DictTag from '../../../components/DictTag/index.vue'
import { useDict } from '../../../hooks/useDict'
import { useUserStore } from '../../../stores/user'
import { useLatestTask } from '../../../hooks/useLatestTask'
const props = defineProps({ posts: Boolean })
const userStore = useUserStore()
const dicts = useDict('sys_org_type', 'sys_org_post_type', 'sys_org_appointment_type', 'sys_normal_disable')
const kind = ref(props.posts ? 'post' : 'org'), selected = ref(null), treeData = ref([]), treeRef = ref()
const listTask = useLatestTask(), detailTask = useLatestTask()
const rows = ref([]), total = ref(0), loading = listTask.pending, visible = ref(false), saving = ref(false), formRef = ref()
const query = reactive({ keyword: '', type: '', status: undefined, includeDescendants: true, pageNum: 1, pageSize: 20 })
const form = reactive({}), roleOptions = ref([]), postOptions = ref([]), userOptions = ref([])
const postTotal = ref(0), userTotal = ref(0), usersLoading = ref(false), postsLoading = ref(false)
const userQuery = reactive({ keyword: '', pageNum: 1, pageSize: 20 }), postQuery = reactive({ keyword: '', pageNum: 1, pageSize: 20 })
let userVersion = 0, postVersion = 0
onScopeDispose(() => { userVersion++; postVersion++ })
const has = (permission) => userStore.permissions.includes(permission)
const prefix = computed(() => `system:org:${kind.value === 'org' ? '' : kind.value + ':'}`)
const can = (action) => has(`${prefix.value}${action}`)
const canAll = computed(() => userStore.profile?.userId === 1 || has('system:org:manageAll'))
const nodeMap = computed(() => { const map = new Map(); function walk(nodes) { nodes.forEach((n) => { map.set(n.id, n); walk(n.children || []) }) } walk(treeData.value); return map })
const selectedNode = computed(() => nodeMap.value.get(selected.value))
const typeOptions = computed(() => dicts[kind.value === 'org' ? 'sys_org_type' : kind.value === 'post' ? 'sys_org_post_type' : 'sys_org_appointment_type'] || [])
const rules = { name: [{ required: true, message: '请输入名称' }], code: [{ required: true, message: '请输入唯一编码' }], type: [{ required: true, message: '请选择类型' }], orgId: [{ required: true, message: '请选择机构' }], userId: [{ required: true, message: '请选择人员' }], postId: [{ required: true, message: '请选择岗位' }], email: [{ type: 'email', message: '请输入正确邮箱', trigger: 'blur' }] }
const displayName = (row) => row.orgName && kind.value === 'org' ? row.orgName : kind.value === 'post' ? row.postName : row.nickname || row.username
const manageable = (row) => canAll.value || nodeMap.value.get(kind.value === 'org' ? row.id : row.orgId)?.manageable
async function load() {
  return listTask.run(() => api.list(kind.value, { ...query, orgId: selected.value }), (data) => {
    rows.value = data.list
    total.value = data.total
    query.pageNum = data.pageNum
    query.pageSize = data.pageSize
  })
}
function changeKind() { rows.value = []; total.value = 0; query.type = ''; search() }

function search() { query.pageNum = 1; load() }
function selectOrg() { search() }
function reset() { Object.assign(query, { keyword: '', type: '', status: undefined, includeDescendants: true, pageNum: 1 }); load() }
function baseForm() { return { id: null, version: null, parentId: selected.value || 0, orgId: selected.value, code: '', name: '', type: '', status: 1, sort: 0, phone: '', email: '', remark: '', roleIds: [], userId: null, postId: null, primary: false } }
async function prepare() {
  if (kind.value === 'post') roleOptions.value = await api.roles()
  if (kind.value === 'member') { await Promise.all([searchUsers(''), searchPosts('')]) }
}
async function openCreate() { Object.assign(form, baseForm()); await detailTask.run(prepare, () => { visible.value = true }) }
async function openEdit(row) {
  Object.assign(form, baseForm(), row, { name: row.orgName && kind.value === 'org' ? row.orgName : row.postName, code: row.orgCode || row.postCode, type: row.orgType || row.postType || row.appointmentType, primary: !!row.isPrimary, roleIds: [...(row.roleIds || [])] })
  const ready = await detailTask.run(prepare, () => {})
  if (!ready) return
  if (kind.value === 'member') {
    if (!userOptions.value.some((u) => u.id === row.userId)) userOptions.value.unshift({ id: row.userId, name: row.nickname || row.username, username: row.username })
    if (!postOptions.value.some((p) => p.id === row.postId)) postOptions.value.unshift({ id: row.postId, postName: row.postName })
  }
  visible.value = true
}
async function refreshContext() { await userStore.refreshAuthorization() }
async function save() {
  if (saving.value || !await formRef.value.validate().catch(() => false)) return
  saving.value = true
  try { await api.save(kind.value, { ...form }); ElMessage.success('保存成功'); visible.value = false; await refreshContext(); await Promise.all([load(), treeRef.value?.reload()]) }
  finally { saving.value = false }
}
async function remove(row) {
  try { await ElMessageBox.confirm(`确定删除“${displayName(row)}”吗？`, '删除确认', { type: 'warning' }) } catch { return }
  await api.remove(kind.value, row); ElMessage.success('删除成功'); if (kind.value === 'org' && row.id === selected.value) selected.value = null
  await refreshContext(); await Promise.all([load(), treeRef.value?.reload()])
}
async function loadUsers(append = false) { const seq = ++userVersion; usersLoading.value = true; try { const data = await api.users({ ...userQuery }); if (seq !== userVersion) return; userOptions.value = append ? [...userOptions.value, ...data.list] : data.list; userTotal.value = data.total } catch { if (seq === userVersion && append) userQuery.pageNum-- } finally { if (seq === userVersion) usersLoading.value = false } }
async function searchUsers(keyword) { userQuery.keyword = keyword; userQuery.pageNum = 1; return loadUsers() }
function moreUsers() { if (usersLoading.value) return; userQuery.pageNum++; loadUsers(true) }
async function loadPosts(append = false) { const seq = ++postVersion; if (!form.orgId) { postOptions.value = []; postTotal.value = 0; postsLoading.value = false; return } postsLoading.value = true; try { const data = await api.posts({ ...postQuery, orgId: form.orgId, includeDescendants: false, status: 1 }); if (seq !== postVersion) return; postOptions.value = append ? [...postOptions.value, ...data.list] : data.list; postTotal.value = data.total } catch { if (seq === postVersion && append) postQuery.pageNum-- } finally { if (seq === postVersion) postsLoading.value = false } }
function searchPosts(keyword) { postQuery.keyword = keyword; postQuery.pageNum = 1; return loadPosts() }
function morePosts() { if (postsLoading.value) return; postQuery.pageNum++; loadPosts(true) }
function orgChanged() { if (kind.value === 'member') { form.postId = null; searchPosts('') } }
onMounted(load)
</script>
<style scoped>
.org-intro{font-size:13px;color:var(--el-text-color-secondary);margin:8px 0 0}.org-layout{display:grid;grid-template-columns:260px minmax(0,1fr);gap:20px;align-items:start}.org-sidebar{padding:18px;position:sticky;top:20px}.org-main{min-width:0}.org-context{display:flex;align-items:center;gap:10px;margin-bottom:20px;font-size:16px}.org-context>span{font-size:12px;color:var(--el-text-color-secondary);margin-left:auto}.org-name-cell{display:flex;align-items:center;gap:10px;padding:6px 0}.org-avatar{width:36px;height:36px;border-radius:11px;background:var(--el-color-primary-light-9);color:var(--el-color-primary);display:grid;place-items:center;flex-shrink:0}.org-name-cell strong{display:block;font-size:13px;font-weight:600}.org-name-cell small{display:block;font-size:12px;color:var(--el-text-color-secondary);margin-top:3px}.org-muted,.org-form-hint,.org-form-note{font-size:12px;color:var(--el-text-color-secondary)}.org-form-hint{margin-left:12px}.org-form-note{line-height:1.6;margin-top:6px}.org-filters :deep(.el-form-item){margin-right:12px}@media(max-width:1100px){.org-layout{grid-template-columns:220px minmax(0,1fr);gap:14px}}@media(max-width:760px){.org-layout{grid-template-columns:1fr}.org-sidebar{position:static;max-height:300px;overflow:auto}.page-title{align-items:flex-start;gap:10px}.org-intro{max-width:240px}}
</style>
