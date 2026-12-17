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
