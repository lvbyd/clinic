export function localDateKey(date = new Date()) {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

export function disablePastDate(date) {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return date.getTime() < today.getTime()
}

const LEGACY_SLOT_LABELS = {
  'M16-A': '08:00–09:00',
  'M16-B': '09:00–10:00',
  'M16-C': '10:00–11:00',
  'M16-D': '14:00–15:00',
  'M16-FOLLOW': '15:00–16:00',
  '复诊资格': '',
  '家属档案A': '',
  '家属档案B': ''
}

/**
 * 格式化号源时段展示文案，屏蔽历史/测试用内部时段代码（如 M16-A、M16-FOLLOW）。
 * - 真实时段（HH:mm-HH:mm）统一格式化为 HH:mm–HH:mm。
 * - 已知历史代码映射为对应真实时段或空串。
 * - 其它非时间格式代码统一回退为空串（仅展示就诊日期）。
 */
export function formatTimeSlot(timeSlot) {
  const raw = String(timeSlot || '').trim()
  if (!raw) return ''
  if (Object.prototype.hasOwnProperty.call(LEGACY_SLOT_LABELS, raw)) {
    return LEGACY_SLOT_LABELS[raw]
  }
  const match = raw.match(/^\s*(\d{1,2}):(\d{2})\s*[-~–]\s*(\d{1,2}):(\d{2})\s*$/)
  if (!match) {
    return ''
  }
  const pad = value => String(value).padStart(2, '0')
  return `${pad(match[1])}:${match[2]}–${pad(match[3])}:${match[4]}`
}

export function formatVisitTime(workDate, timeSlot) {
  const dateText = String(workDate || '').trim()
  const slotText = formatTimeSlot(timeSlot)
  if (!dateText && !slotText) return '待确认'
  return slotText ? `${dateText} ${slotText}`.trim() : dateText
}

/**
 * 处理存量通知、工作台摘要等自由文本中夹带的内部时段代码。
 * 已知 M16 代码替换为就诊时段，其他 M16-* 内部代码直接隐藏。
 */
export function sanitizeTimeSlotText(value) {
  let text = String(value || '')
  if (!text) return ''
  Object.entries(LEGACY_SLOT_LABELS)
    .filter(([, label]) => label)
    .sort(([left], [right]) => right.length - left.length)
    .forEach(([code, label]) => {
      text = text.split(code).join(label)
    })
  return text.replace(/M16-[A-Z0-9-]+/gi, '').replace(/\s{2,}/g, ' ').trim()
}

export function isSlotExpired(dateKey, timeSlot, now = new Date()) {
  if (!dateKey || !timeSlot) return false
  const todayKey = localDateKey(now)
  if (dateKey < todayKey) return true
  if (dateKey > todayKey) return false
  const match = String(timeSlot).match(/^\s*(\d{1,2}):(\d{2})\s*[-~]\s*(\d{1,2}):(\d{2})/)
  if (!match) return false
  const startMinutes = Number(match[1]) * 60 + Number(match[2])
  const nowMinutes = now.getHours() * 60 + now.getMinutes()
  return startMinutes <= nowMinutes
}

export const ALL_DAY_SLOTS = Array.from({ length: 24 }, (_, hour) =>
  `${String(hour).padStart(2, '0')}:00-${String(hour + 1).padStart(2, '0')}:00`)

const SLOT_GROUPS = [
  { key: 'night', label: '夜间 00:00–06:00', from: 0, to: 6 },
  { key: 'morning', label: '上午 06:00–12:00', from: 6, to: 12 },
  { key: 'afternoon', label: '下午 12:00–18:00', from: 12, to: 18 },
  { key: 'evening', label: '晚间 18:00–24:00', from: 18, to: 24 }
]

function slotStartHour(timeSlot) {
  const match = String(timeSlot || '').match(/^\s*(\d{1,2}):(\d{2})\s*[-~–]/)
  if (!match) return null
  const hour = Number(match[1])
  return Number.isNaN(hour) ? null : hour
}

/**
 * 按夜间/上午/下午/晚间把号源时段分组，避免 24 个时段挤成一长条。
 * 非标准历史时段归入「其他时段」，不丢弃。
 */
export function groupSlots(slots) {
  const buckets = SLOT_GROUPS.map(group => ({ ...group, slots: [] }))
  const others = []
  ;(slots || []).forEach(slot => {
    const hour = slotStartHour(slot?.timeSlot)
    const target = hour === null ? null : buckets.find(group => hour >= group.from && hour < group.to)
    if (target) {
      target.slots.push(slot)
    } else {
      others.push(slot)
    }
  })
  const groups = buckets.filter(group => group.slots.length)
  if (others.length) {
    groups.push({ key: 'other', label: '其他时段', from: null, to: null, slots: others })
  }
  return groups
}

export function isSlotCurrent(dateKey, timeSlot, now = new Date()) {
  if (!dateKey || !timeSlot) return false
  if (dateKey !== localDateKey(now)) return false
  const match = String(timeSlot).match(/^\s*(\d{1,2}):(\d{2})\s*[-~]\s*(\d{1,2}):(\d{2})/)
  if (!match) return false
  const startMinutes = Number(match[1]) * 60 + Number(match[2])
  const endMinutes = Number(match[3]) * 60 + Number(match[4])
  const nowMinutes = now.getHours() * 60 + now.getMinutes()
  return startMinutes <= nowMinutes && nowMinutes < endMinutes
}
