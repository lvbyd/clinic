export const PENDING_SORT_KEY = 'clinic.pendingCharge.sort'
export const CHARGE_RECORD_SORT_KEY = 'clinic.patient.chargeRecord.sort'

export function normalizeSort(value) {
  return String(value || '').trim().toLowerCase() === 'asc' ? 'asc' : 'desc'
}

export function readStoredSort(key = PENDING_SORT_KEY) {
  if (typeof window === 'undefined') return 'desc'
  try {
    return normalizeSort(window.localStorage.getItem(key))
  } catch {
    return 'desc'
  }
}

export function writeStoredSort(key, value) {
  if (typeof window === 'undefined') return
  try {
    window.localStorage.setItem(key, normalizeSort(value))
  } catch {
    // 隐私模式或禁用存储时忽略，保持本次会话内排序生效
  }
}

export function formatDateTime(value) {
  const text = String(value || '').trim()
  if (!text) return '—'
  const normalized = text.includes('T') ? text.replace('T', ' ') : text
  return normalized.slice(0, 19)
}
