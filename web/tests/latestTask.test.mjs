import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createLatestTask } from '../src/utils/latestTask.js'

function deferred() {
  let resolve, reject
  const promise = new Promise((yes, no) => { resolve = yes; reject = no })
  return { promise, resolve, reject }
}
test('a late response cannot replace the latest query or release its loading state', async () => {
  const states = [], rows = [], task = createLatestTask((value) => states.push(value))
  const old = deferred(), current = deferred()
  const first = task.run(() => old.promise, (data) => rows.push(data))
  const second = task.run(() => current.promise, (data) => rows.push(data))
  old.resolve('old')
  assert.equal(await first, false)
  assert.deepEqual(states, [true, true])
  current.resolve('current')
  assert.equal(await second, true)
  assert.deepEqual(rows, ['current'])
  assert.deepEqual(states, [true, true, false])
})
test('failed queries release loading and allow retry', async () => {
  let pending = false
  const task = createLatestTask((value) => { pending = value })
  assert.equal(await task.run(() => Promise.reject(new Error('network')), () => assert.fail()), false)
  assert.equal(pending, false)
  assert.equal(await task.run(() => Promise.resolve(1), (value) => assert.equal(value, 1)), true)
})
test('clearing selection invalidates an in-flight child query', async () => {
  const task = createLatestTask(), response = deferred()
  const result = task.run(() => response.promise, () => assert.fail('stale result'))
  task.invalidate()
  response.resolve([])
  assert.equal(await result, false)
})
test('unmounted views never accept results or run new requests', async () => {
  const task = createLatestTask(), response = deferred()
  const result = task.run(() => response.promise, () => assert.fail('unmounted update'))
  task.dispose()
  response.resolve([])
  assert.equal(await result, false)
  assert.equal(await task.run(() => assert.fail('disposed request'), () => {}), false)
})
