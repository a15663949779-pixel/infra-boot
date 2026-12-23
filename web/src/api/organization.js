import request from './request'
const paths = { org: '/system/org', post: '/system/org/posts', member: '/system/org/members' }
export const organizationApi = {
  tree: () => request.get('/system/org/tree'),
  list: (kind, params) => request.get(paths[kind], { params }),
  save: (kind, data) => data.id ? request.put(paths[kind], data) : request.post(paths[kind], data),
  remove: (kind, row) => request.delete(`${paths[kind]}/${row.id}`, { params: { version: row.version } }),
  posts: (params) => request.get('/system/org/post-options', { params }),
  roles: () => request.get('/system/org/roles'),
  users: (params) => request.get('/system/org/users', { params })
}
