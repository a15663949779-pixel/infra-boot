export function normalizeMenuPath(parentPath, menu) {
  if (!menu.path) {
    return parentPath || '/'
  }
  if (menu.path.startsWith('/')) {
    return menu.path
  }
  const prefix = parentPath && parentPath !== '/' ? parentPath : ''
  return `${prefix}/${menu.path}`.replace(/\/+/g, '/')
}

export function flattenVisibleMenus(menus, parentPath = '') {
  const result = []
  menus.forEach((menu) => {
    const fullPath = normalizeMenuPath(parentPath, menu)
    const { children, ...rest } = menu
    const item = { ...rest, fullPath }
    if (menu.visible !== 0 && menu.menuType !== 2) {
      result.push(item)
    }
    if (children?.length) {
      result.push(...flattenVisibleMenus(children, fullPath))
    }
  })
  return result
}

export function buildTreeFromFlat(list) {
  const nodeMap = new Map()
  const roots = []
  list.forEach((item) => {
    nodeMap.set(item.id, { ...item, children: [] })
  })
  nodeMap.forEach((node) => {
    if (node.parentId && node.parentId !== 0 && nodeMap.has(node.parentId)) {
      nodeMap.get(node.parentId).children.push(node)
    } else {
      roots.push(node)
    }
  })
  const sortTree = (nodes) => {
    nodes.sort((a, b) => (a.sort ?? 0) - (b.sort ?? 0))
    nodes.forEach((node) => sortTree(node.children))
    return nodes
  }
  return sortTree(roots)
}

export function addFullPathToTree(menus, parentPath = '') {
  return menus.map((menu) => {
    const fullPath = normalizeMenuPath(parentPath, menu)
    const item = { ...menu, fullPath }
    if (menu.children?.length) {
      item.children = addFullPathToTree(menu.children, fullPath)
    }
    return item
  })
}

export function countMenuItems(menus) {
  let count = 0
  menus.forEach((menu) => {
    count++
    if (menu.children?.length) {
      count += countMenuItems(menu.children)
    }
  })
  return count
}

// Selecting a button requires its page and directory, never its siblings.
export function withMenuAncestors(ids, menus) {
  const parents = new Map(menus.map((menu) => [menu.id, menu.parentId]))
  const selected = new Set(ids)
  ids.forEach((id) => {
    const seen = new Set([id])
    let parent = parents.get(id)
    while (parent && parents.has(parent) && !seen.has(parent)) {
      seen.add(parent)
      selected.add(parent)
      parent = parents.get(parent)
    }
  })
  return [...selected]
}
