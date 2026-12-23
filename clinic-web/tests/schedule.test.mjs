import test from 'node:test'
import assert from 'node:assert/strict'
import {
  ALL_DAY_SLOTS,
  formatTimeSlot,
  formatVisitTime,
  groupSlots,
  isSlotCurrent,
  isSlotExpired,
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

test('all day slots cover 24 hourly ranges', () => {
  assert.equal(ALL_DAY_SLOTS.length, 24)
  assert.equal(ALL_DAY_SLOTS[0], '00:00-01:00')
  assert.equal(ALL_DAY_SLOTS[23], '23:00-24:00')
  assert.equal(formatTimeSlot('23:00-24:00'), '23:00–24:00')
})

test('slots are grouped by night morning afternoon evening', () => {
  const groups = groupSlots(ALL_DAY_SLOTS.map(timeSlot => ({ timeSlot })))
  assert.deepEqual(groups.map(group => group.key), ['night', 'morning', 'afternoon', 'evening'])
  assert.deepEqual(groups.map(group => group.slots.length), [6, 6, 6, 6])
  const withLegacy = groupSlots([{ timeSlot: 'M16-A' }, { timeSlot: '09:00-10:00' }])
  assert.equal(withLegacy[withLegacy.length - 1].key, 'other')
})

test('ended and current slots are distinguished for today', () => {
  const now = new Date(2026, 11, 21, 21, 30)
  const today = '2026-12-21'
  assert.equal(isSlotExpired(today, '20:00-21:00', now), true)
  assert.equal(isSlotExpired(today, '21:00-22:00', now), true)
  assert.equal(isSlotExpired(today, '23:00-24:00', now), false)
  assert.equal(isSlotCurrent(today, '21:00-22:00', now), true)
  assert.equal(isSlotCurrent(today, '22:00-23:00', now), false)
  assert.equal(isSlotExpired('2026-12-22', '08:00-09:00', now), false)
})

test('registration closes at the slot start minute', () => {
  assert.equal(isSlotExpired('2026-12-21', '09:00-10:00', new Date(2026, 11, 21, 8, 59)), false)
  assert.equal(isSlotExpired('2026-12-21', '09:00-10:00', new Date(2026, 11, 21, 9, 0)), true)
})
