const componentMap = {
  'system/org/index': () => import('../views/system/org/OrgView.vue'),
  'system/org-post/index': () => import('../views/system/org-post/OrgPostView.vue'),
  'dashboard/DashboardView': () => import('../views/dashboard/DashboardView.vue'),
  'dashboard/OperationDashboard': () => import('../views/dashboard/OperationDashboard.vue'),
  'system/user/index': () => import('../views/system/user/UserView.vue'),
  'system/role/index': () => import('../views/system/role/RoleView.vue'),
  'system/menu/index': () => import('../views/system/menu/MenuView.vue'),
  'system/operlog/index': () => import('../views/system/operlog/OperLogView.vue'),
  'system/dict/index': () => import('../views/system/dict/DictView.vue'),
}

export function resolveComponent(component) {
  return componentMap[component] || null
}
