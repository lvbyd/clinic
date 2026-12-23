import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'

const source = readFileSync(new URL('../src/store/patient.js', import.meta.url), 'utf8')
  .replace(/^import .*\r?\n/gm, '')
  .replace('export const usePatientStore =', 'globalThis.usePatientStore =')

function createStore(summary) {
  const context = {
    patientApi: { summary },
    experienceApi: {},
    localStorage: { getItem: () => null, setItem() {}, removeItem() {} },
    defineStore: (_name, options) => () => {
      const store = options.state()
      for (const [name, action] of Object.entries(options.actions)) store[name] = action.bind(store)
      return store
    }
  }
  runInNewContext(source, context)
  return context.usePatientStore()
}

test('payment refresh keeps the newest summary when an older request finishes later', async () => {
  const pending = []
  const store = createStore(() => new Promise(resolve => pending.push(resolve)))
  const initial = store.loadSummary()
  const paymentRefresh = store.loadSummary({ force: true, silent: true })
  pending[1]({ pendingChargeCount: 0 })
  await paymentRefresh
  pending[0]({ pendingChargeCount: 2 })
  await initial
  assert.equal(store.summary.pendingChargeCount, 0)
  assert.equal(store.summaryLoading, false)
})

test('patient switch clears loading and discards the previous patient summary', async () => {
  let resolve
  const store = createStore(() => new Promise(done => { resolve = done }))
  const initial = store.loadSummary()
  store.select(2)
  resolve({ pendingChargeCount: 3 })
  await initial
  assert.equal(store.summary, null)
  assert.equal(store.summaryLoaded, false)
  assert.equal(store.summaryLoading, false)
})
