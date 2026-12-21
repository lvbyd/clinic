import test from 'node:test'
import assert from 'node:assert/strict'
import {
  formatTimeSlot,
  formatVisitTime,
  sanitizeTimeSlotText
} from '../src/utils/schedule.js'

test('legacy M16 visit time codes are mapped before display', () => {
  assert.equal(formatTimeSlot('M16-A'), '08:00–09:00')
  assert.equal(formatVisitTime('2026-12-21', 'M16-FOLLOW'), '2026-12-21 15:00–16:00')
  assert.equal(formatVisitTime('2026-12-21', 'M16-UNKNOWN'), '2026-12-21')
  assert.equal(formatTimeSlot('M16-UNKNOWN'), '')
})

test('free-form messages remove legacy internal time codes', () => {
  assert.equal(
    sanitizeTimeSlotText('请于 M16-A 到院，原时段 M16-C，旧代码 M16-OTHER。'),
    '请于 08:00–09:00 到院，原时段 10:00–11:00，旧代码 。'
  )
})
