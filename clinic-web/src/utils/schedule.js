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
  const endMinutes = Number(match[3]) * 60 + Number(match[4])
  const nowMinutes = now.getHours() * 60 + now.getMinutes()
  return endMinutes <= nowMinutes
}
