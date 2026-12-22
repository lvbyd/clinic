import test from 'node:test'
import assert from 'node:assert/strict'
import {
  PENDING_SORT_KEY,
  formatDateTime,
  normalizeSort,
  readStoredSort,
  writeStoredSort
} from '../src/utils/pendingSort.js'

test('normalizeSort defaults to desc and accepts asc case-insensitively', () => {
  assert.equal(normalizeSort('asc'), 'asc')
  assert.equal(normalizeSort(' ASC '), 'asc')
  assert.equal(normalizeSort('desc'), 'desc')
  assert.equal(normalizeSort('bogus'), 'desc')
  assert.equal(normalizeSort(null), 'desc')
})

test('sort choice is remembered in localStorage', () => {
  const store = new Map()
  globalThis.window = {
    localStorage: {
      getItem: key => (store.has(key) ? store.get(key) : null),
      setItem: (key, value) => store.set(key, String(value))
    }
  }
  assert.equal(readStoredSort(PENDING_SORT_KEY), 'desc')
  writeStoredSort(PENDING_SORT_KEY, 'asc')
  assert.equal(store.get(PENDING_SORT_KEY), 'asc')
  assert.equal(readStoredSort(PENDING_SORT_KEY), 'asc')
  writeStoredSort(PENDING_SORT_KEY, 'unknown')
  assert.equal(readStoredSort(PENDING_SORT_KEY), 'desc')
  delete globalThis.window
})

test('formatDateTime keeps full date and time for order checking', () => {
  assert.equal(formatDateTime('2026-12-18T09:05:07'), '2026-12-18 09:05:07')
  assert.equal(formatDateTime('2026-12-18 09:05:07'), '2026-12-18 09:05:07')
  assert.equal(formatDateTime(''), '—')
})
