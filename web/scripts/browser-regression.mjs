import assert from 'node:assert/strict'
import { pathToFileURL } from 'node:url'
import { isAbsolute, join } from 'node:path'
import { mkdir } from 'node:fs/promises'

// Run against the Vite dev server; store checks import the application's actual modules.
const moduleName = process.env.PLAYWRIGHT_MODULE || 'playwright-core'
const { chromium } = await import(isAbsolute(moduleName) ? pathToFileURL(moduleName).href : moduleName)
const browser = await chromium.launch({ headless: true, executablePath: process.env.BROWSER_EXECUTABLE || undefined })
const base = process.env.BASE_URL || 'http://127.0.0.1:5174'
const errors = [], results = []
const permissions = ['user', 'role', 'menu'].flatMap((name) => ['list', 'query', 'add', 'edit', 'delete'].map((action) => `system:${name}:${action}`))
permissions.push('system:dict:list', 'system:dict:add', 'system:dict:edit', 'system:dict:remove', 'system:org:list', 'system:org:add', 'system:org:edit', 'system:org:remove', 'system:org:manageAll', 'system:org:member:list')
const menus = [{ id: 10, parentId: 0, menuName: '系统管理', path: '/system', menuType: 0, visible: 1, children: [
  { id: 11, parentId: 10, menuName: '用户管理', path: 'user', component: 'system/user/index', menuType: 1, visible: 1, perms: 'system:user:list' },
  { id: 12, parentId: 10, menuName: '角色管理', path: 'role', component: 'system/role/index', menuType: 1, visible: 1, perms: 'system:role:list' },
  { id: 13, parentId: 10, menuName: '字典管理', path: 'dict', component: 'system/dict/index', menuType: 1, visible: 1, perms: 'system:dict:list' },
  { id: 14, parentId: 10, menuName: '机构管理', path: 'org', component: 'system/org/index', menuType: 1, visible: 1, perms: 'system:org:list' }
] }]
const flatMenus = [
  { id: 100, parentId: 0, menuName: '权限目录', menuType: 0 },
  { id: 101, parentId: 100, menuName: '测试页面', menuType: 1 },
  { id: 102, parentId: 101, menuName: '已授权查看', menuType: 2 },
  { id: 103, parentId: 101, menuName: '未授权删除', menuType: 2 },
  { id: 104, parentId: 101, menuName: '已有停用授权', menuType: 2, status: 0 }
]
const normal = [{ dictLabel: '正常', dictValue: '1', listClass: 'success' }, { dictLabel: '停用', dictValue: '0', listClass: 'info' }]
const pageResult = (list, params) => ({ list, total: list.length, pageNum: Number(params.get('pageNum') || 1), pageSize: Number(params.get('pageSize') || 20) })

async function setup({ menuData = menus, perms = permissions } = {}) {
  const context = await browser.newContext({ viewport: { width: 1440, height: 1000 } })
  await context.addInitScript(() => localStorage.setItem('vibe_admin_token', 'qa-token'))
  const page = await context.newPage(), calls = new Map()
  let savedRole, dictRevision = 0
  page.on('pageerror', (error) => errors.push(error.message))
  await page.route(`${base}/api/**`, async (route) => {
    const request = route.request(), url = new URL(request.url()), path = url.pathname.replace(/^\/api/, ''), params = url.searchParams
    calls.set(path, (calls.get(path) || 0) + 1)
    const send = (data, code = 200) => route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ code, data }) })
    if (path === '/system/user/profile') return send({ userId: 1, username: 'qa-admin', nickname: '测试管理员', permissions: perms, roles: ['admin'] })
    if (path === '/system/menu/tree') return send(menuData)
    if (path === '/system/menu/options') return send(flatMenus)
    if (path === '/system/role/options') return send([{ id: 2, roleName: '业务角色' }])
    if (path === '/system/role/2/menus') return send([100, 101, 102, 104])
    if (path === '/system/role/2') return send({ id: 2, roleName: '业务角色', roleKey: 'business', status: 1 })
    if (path === '/system/role' && request.method() === 'PUT') { savedRole = request.postDataJSON(); return send(null) }
    if (path === '/system/role') return send(pageResult([{ id: 2, roleName: '业务角色', roleKey: 'business', status: 1 }], params))
    if (path === '/system/user/2') return send({ id: 2, username: 'editable-user', nickname: 'Editable user', status: 1 })
    if (path === '/system/user/2/roles') return send([])
    if (path === '/system/user') {
      const username = params.get('username') || 'initial'
      if (username === 'old') await new Promise((resolve) => setTimeout(resolve, 350))
      return send(pageResult([{ id: 2, username, nickname: username, status: 1 }], params))
    }
    if (path.startsWith('/system/dict/data/type/')) {
      const type = path.split('/').at(-1)
      if (type === 'qa_status') {
        const revision = ++dictRevision
        await new Promise((resolve) => setTimeout(resolve, revision === 2 ? 150 : 30))
        return send([{ dictLabel: `字典版本${revision}`, dictValue: '1' }])
      }
      return send(type === 'sys_normal_disable' ? normal : [{ dictLabel: '公司', dictValue: 'COMPANY' }])
    }
    if (path === '/system/dict/type/list') return send(pageResult([{ dictId: 1, dictName: '已停用字典', dictType: 'qa_disabled', status: 0 }, { dictId: 2, dictName: '当前字典', dictType: 'qa_current', status: 1 }], params))
    if (path === '/system/dict/data/list') {
      if (params.get('dictType') === 'qa_disabled') await new Promise((resolve) => setTimeout(resolve, 300))
      return send(pageResult([{ dictCode: 1, dictLabel: params.get('dictType'), dictValue: '1', status: 1 }], params))
    }
    if (path === '/system/org/tree') return send([{ id: 1, orgName: '总部', orgCode: 'ROOT', manageable: true, status: 1, children: [] }])
    if (path === '/system/org') return send(pageResult([{ id: 1, orgName: '总部', orgCode: 'ROOT', orgType: 'COMPANY', manageable: true, status: 1 }], params))
    if (path.startsWith('/qa/expired')) { await new Promise((resolve) => setTimeout(resolve, 100)); return send(null, 401) }
    return send([])
  })
  return { context, page, calls, savedRole: () => savedRole }
}

try {
  const fixture = await setup(), { page, calls } = fixture
  await page.goto(`${base}/system/role`)
  await page.getByRole('heading', { name: '角色管理', exact: true }).waitFor()
  await page.getByRole('button', { name: '编辑', exact: true }).click()
  await page.getByRole('dialog', { name: '编辑角色' }).waitFor()
  const ungranted = page.getByRole('treeitem').filter({ has: page.locator('.el-tree-node__label', { hasText: '未授权删除' }) }).last()
  assert.equal(await ungranted.getAttribute('aria-checked'), 'false')
  await page.getByRole('button', { name: '保存', exact: true }).click()
  await page.getByRole('dialog', { name: '编辑角色' }).waitFor({ state: 'hidden' })
  assert.deepEqual([...fixture.savedRole().menuIds].sort(), [100, 101, 102, 104])
  results.push('角色回显保留已有停用授权，保存不勾选未授权兄弟按钮')

  await page.goto(`${base}/system/user`)
  const userInput = page.getByPlaceholder('请输入用户名').first()
  await userInput.fill('old'); await page.getByRole('button', { name: '搜索', exact: true }).click()
  await userInput.fill('latest'); await page.getByRole('button', { name: '搜索', exact: true }).click()
  await page.locator('.user-name', { hasText: 'latest' }).waitFor()
  await page.waitForTimeout(450)
  assert.equal(await page.locator('.user-name').innerText(), 'latest')
  assert.equal(calls.get('/system/role/options'), undefined)
  results.push('列表慢响应不能覆盖新查询，单纯列表不加载授权选项')

  await page.goto(`${base}/system/dict`)
  await page.getByRole('cell', { name: '已停用字典', exact: true }).click()
  await page.getByRole('cell', { name: '当前字典', exact: true }).click()
  await page.getByRole('cell', { name: 'qa_current', exact: true }).last().waitFor()
  await page.waitForTimeout(400)
  assert.equal(await page.getByRole('cell', { name: 'qa_disabled', exact: true }).count(), 1)
  assert.equal(await page.getByRole('cell', { name: 'qa_current', exact: true }).count(), 2)
  results.push('停用字典可见，切换类型不会被旧数据覆盖')

  await page.goto(`${base}/profile`)
  await page.getByRole('heading', { name: '个人资料', exact: true }).waitFor()
  await page.reload()
  await page.getByRole('heading', { name: '个人资料', exact: true }).waitFor()
  results.push('个人资料直达与刷新由前端接管，不被资源代理拦截')
  const profileCalls = calls.get('/system/user/profile'), menuCalls = calls.get('/system/menu/tree')
  await page.evaluate(async () => {
    const { useUserStore } = await import('/src/stores/user.js'), store = useUserStore()
    await Promise.all([store.loadUserContext(), store.loadUserContext(), store.loadUserContext()])
  })
  assert.equal(calls.get('/system/user/profile') - profileCalls, 1)
  assert.equal(calls.get('/system/menu/tree') - menuCalls, 1)
  results.push('Pinia 开发代理下并发身份刷新仍只请求一次用户与菜单')
  const cache = await page.evaluate(async () => {
    const { useDictStore } = await import('/src/stores/dict.js'), store = useDictStore()
    store.removeDict('qa_status')
    await Promise.all([store.getDict('qa_status'), store.getDict('qa_status'), store.getDict('qa_status')])
    store.removeDict('qa_status')
    const old = store.getDict('qa_status')
    store.removeDict('qa_status')
    await store.getDict('qa_status')
    await old
    return store.cache.qa_status[0].dictLabel
  })
  assert.equal(calls.get('/system/dict/data/type/qa_status'), 3)
  assert.equal(cache, '字典版本3')
  results.push('同字典并发请求合并，失效前旧请求不能污染新缓存')

  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto(`${base}/system/org`)
  await page.getByRole('heading', { name: '机构管理', exact: true }).waitFor()
  await page.getByRole('button', { name: '新增机构', exact: true }).click()
  await page.getByRole('dialog', { name: '新增机构', exact: true }).waitFor()
  const rect = await page.getByRole('dialog', { name: '新增机构', exact: true }).boundingBox()
  assert.ok(rect.x >= 0 && rect.x + rect.width <= 391)
  assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth))
  await page.getByRole('button', { name: '取消', exact: true }).click()
  await page.getByRole('button', { name: '切换到黑暗模式' }).click()
  assert.ok(await page.locator('html').evaluate((node) => node.classList.contains('dark')))
  await page.waitForTimeout(350) // Let the closing dialog and theme transition finish before capture.
  if (process.env.OUTPUT_DIR) {
    await mkdir(process.env.OUTPUT_DIR, { recursive: true })
    await page.screenshot({ path: join(process.env.OUTPUT_DIR, 'organization-mobile-dark.png'), fullPage: true })
  }
  results.push('390px窄屏无横向溢出，弹窗可见，暗色模式可切换')
  await fixture.context.close()

  const empty = await setup({ menuData: [], perms: [] })
  await empty.page.goto(`${base}/`)
  await empty.page.getByRole('heading', { name: '个人资料', exact: true }).waitFor()
  assert.equal(new URL(empty.page.url()).pathname, '/profile')
  results.push('没有菜单的账号可进入个人资料，不空白或重定向循环')
  await empty.context.close()

  const readonly = await setup({ perms: ['system:user:list'] })
  await readonly.page.goto(`${base}/system/user`)
  await readonly.page.getByRole('heading', { name: '用户管理', exact: true }).waitFor()
  assert.equal(await readonly.page.getByRole('button', { name: '新增用户', exact: true }).count(), 0)
  assert.equal(await readonly.page.getByRole('button', { name: '编辑', exact: true }).count(), 0)
  assert.equal(await readonly.page.getByRole('button', { name: '删除', exact: true }).count(), 0)
  assert.equal(readonly.calls.get('/system/role/options'), undefined)
  results.push('只读账号不显示写操作，也不请求未授权选项')
  await readonly.page.goto(`${base}/profile`)
  await readonly.page.getByRole('heading', { name: '个人资料', exact: true }).waitFor()
  await readonly.page.evaluate(async () => {
    const { default: request } = await import('/src/api/request.js')
    await Promise.allSettled([request.get('/qa/expired-a'), request.get('/qa/expired-b')])
  })
  await readonly.page.waitForURL('**/login')
  assert.equal(await readonly.page.locator('.el-message--error').count(), 1)
  assert.equal(await readonly.page.getByPlaceholder('验证码').count(), 0)
  results.push('并发会话失效只提示一次并退出，登录页不再提供虚假验证码')
  await readonly.context.close()
  const editOnly = await setup({ perms: ['system:user:list', 'system:user:edit', 'system:role:list', 'system:role:edit'] })
  await editOnly.page.goto(`${base}/system/user`)
  await editOnly.page.getByRole('button', { name: '编辑', exact: true }).click()
  await editOnly.page.getByRole('dialog', { name: '编辑用户' }).waitFor()
  await editOnly.page.getByRole('dialog').getByRole('button', { name: '取消', exact: true }).click()
  await editOnly.page.goto(`${base}/system/role`)
  await editOnly.page.getByRole('button', { name: '编辑', exact: true }).click()
  await editOnly.page.getByRole('dialog', { name: '编辑角色' }).waitFor()
  results.push('仅编辑权限也能打开用户和角色编辑弹窗，不依赖额外查询权限')
  await editOnly.context.close()
  assert.deepEqual(errors, [])
  console.log(JSON.stringify({ passed: results.length, results, pageErrors: errors }, null, 2))
} finally {
  await browser.close()
}
