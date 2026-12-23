import { test } from 'node:test'
import assert from 'node:assert/strict'
import { withMenuAncestors } from '../src/utils/menu.js'
const menus = [
  { id: 1, parentId: 0 }, { id: 2, parentId: 1 },
  { id: 3, parentId: 2 }, { id: 4, parentId: 2 }, { id: 5, parentId: 1 }
]
test('selecting a button includes only its page and ancestors', () => {
  assert.deepEqual(new Set(withMenuAncestors([3], menus)), new Set([1, 2, 3]))
})
test('opening and saving an existing partial role never adds sibling permissions', () => {
  assert.deepEqual(new Set(withMenuAncestors([1, 2, 3], menus)), new Set([1, 2, 3]))
})
test('selecting a directory never grants its descendants', () => {
  assert.deepEqual(withMenuAncestors([1], menus), [1])
})
test('malformed legacy ancestor cycles do not hang the permission selector', () => {
  assert.deepEqual(new Set(withMenuAncestors([1], [{ id: 1, parentId: 2 }, { id: 2, parentId: 1 }])), new Set([1, 2]))
})
