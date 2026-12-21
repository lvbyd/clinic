import test from 'node:test'
import assert from 'node:assert/strict'
import {
  RESTORE_TTL_MS,
  clearPendingRestore,
  markPendingRestore,
  restorePortalScroll
} from '../src/utils/portalScroll.js'

test('slow portal requests still restore scroll within the 30 second window', async () => {
  const originalNow = Date.now
  const originalWindow = globalThis.window
  const originalRaf = globalThis.requestAnimationFrame
  let now = 1_000_000
  const fakeWindow = {
    scrollY: 0,
    scrollTo({ top, left = 0 }) {
      this.scrollY = top
      this.scrollX = left
    }
  }

  Date.now = () => now
  globalThis.window = fakeWindow
  globalThis.requestAnimationFrame = callback => {
    callback(now)
    return 1
  }

  try {
    clearPendingRestore()
    markPendingRestore('/', { top: 620, left: 0 })
    now += RESTORE_TTL_MS - 1

    const restored = await restorePortalScroll('/')

    assert.equal(restored, true)
    assert.equal(fakeWindow.scrollY, 620)
  } finally {
    clearPendingRestore()
    Date.now = originalNow
    globalThis.window = originalWindow
    globalThis.requestAnimationFrame = originalRaf
  }
})
