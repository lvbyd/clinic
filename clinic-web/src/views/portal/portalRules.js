import {
  ARTICLE_CATEGORIES,
  buildArticleQueryParams,
  filterArticlesByCategory
} from '../../utils/articleFilter'

export { ARTICLE_CATEGORIES, buildArticleQueryParams, filterArticlesByCategory }

/**
 * 门户首页精选科室顺序与数量规则：
 * 1. 按常用科室优先级匹配：全科医疗科、内科、儿科、妇科、中医科、口腔科、心血管内科、康复科。
 * 2. 若某指定科室缺失，则从接口返回的其余科室中按原顺序（后端已按 sort_no, id 升序）依次补位。
 * 3. 最终最多展示 8 个临床科室。
 */
export const FEATURED_DEPT_NAMES = [
  '全科医疗科',
  '内科',
  '儿科',
  '妇科',
  '中医科',
  '口腔科',
  '心血管内科',
  '康复科'
]
export const FEATURED_DEPT_LIMIT = 8

/**
 * 门户首页精选专家规则：
 * 1. 优先主任医师，其次副主任医师，再次主治医师、住院医师，其余职称排后。
 * 2. 同职称下按所在科室 sort_no 升序（使用科室接口返回的顺序索引，缺失时回退医生接口原始顺序）。
 * 3. 最终取前 8 名临床医生展示。
 */
export const FEATURED_DOCTOR_LIMIT = 8
const TITLE_RANK = {
  主任医师: 0,
  副主任医师: 1,
  主治医师: 2,
  住院医师: 3
}

/**
 * 门户首页服务动态与就医提醒展示规则：
 * 1. 置顶优先（isTop === 1），再按发布时间倒序（同时间按 id 倒序）。
 * 2. 若接口未返回 isTop 字段，则尊重后端 ORDER BY is_top DESC, publish_time DESC, id DESC 的原始顺序。
 * 3. 「全部」tab 最多展示前 4 条；切换具体分类 tab 时，从完整列表中过滤该分类并最多展示 4 条，确保各分类有内容时均可见。
 */
export const FEATURED_ARTICLE_LIMIT = 4

export const SERVICE_PILLS = [
  '全科门诊',
  '慢病健康管理',
  '用药咨询与药房服务',
  '患者自助挂号缴费与处方查询'
]

export const PUBLIC_FALLBACK_TEXT = '请以医院最新公告为准'

export function publicText(value, fallback = PUBLIC_FALLBACK_TEXT) {
  const text = String(value || '').trim()
  if (!text || text.includes('请管理员')) {
    return fallback
  }
  return text
}

export function selectFeaturedDepartments(departments = []) {
  const list = Array.isArray(departments) ? departments : []
  const picked = []
  const pickedIds = new Set()

  for (const name of FEATURED_DEPT_NAMES) {
    const match = list.find(item => item && item.name === name && !pickedIds.has(item.id))
    if (match) {
      picked.push(match)
      pickedIds.add(match.id)
    }
    if (picked.length >= FEATURED_DEPT_LIMIT) {
      return picked
    }
  }

  for (const item of list) {
    if (!item || pickedIds.has(item.id)) {
      continue
    }
    picked.push(item)
    pickedIds.add(item.id)
    if (picked.length >= FEATURED_DEPT_LIMIT) {
      break
    }
  }

  return picked
}

export function selectFeaturedDoctors(doctors = [], departments = []) {
  const list = Array.isArray(doctors) ? doctors : []
  const deptOrder = new Map()
  ;(Array.isArray(departments) ? departments : []).forEach((dept, index) => {
    if (dept && dept.id != null) {
      deptOrder.set(String(dept.id), index)
    }
  })

  return list
    .map((doctor, index) => ({ doctor, index }))
    .sort((left, right) => {
      const rankLeft = TITLE_RANK[left.doctor?.title] ?? 9
      const rankRight = TITLE_RANK[right.doctor?.title] ?? 9
      if (rankLeft !== rankRight) {
        return rankLeft - rankRight
      }
      const deptLeft = deptOrder.get(String(left.doctor?.deptId)) ?? Number.MAX_SAFE_INTEGER
      const deptRight = deptOrder.get(String(right.doctor?.deptId)) ?? Number.MAX_SAFE_INTEGER
      if (deptLeft !== deptRight) {
        return deptLeft - deptRight
      }
      return left.index - right.index
    })
    .slice(0, FEATURED_DOCTOR_LIMIT)
    .map(item => item.doctor)
}

export function sortArticlesByPriority(articles = []) {
  const list = Array.isArray(articles) ? articles : []
  const hasIsTop = list.some(item => item && item.isTop != null)
  if (!hasIsTop) {
    return [...list]
  }
  return [...list].sort((left, right) => {
    const topDiff = Number(right?.isTop === 1) - Number(left?.isTop === 1)
    if (topDiff !== 0) {
      return topDiff
    }
    const timeLeft = String(left?.publishTime || '')
    const timeRight = String(right?.publishTime || '')
    if (timeLeft !== timeRight) {
      return timeRight.localeCompare(timeLeft)
    }
    return Number(right?.id || 0) - Number(left?.id || 0)
  })
}

export function selectFeaturedArticles(articles = [], category = '全部') {
  const sorted = sortArticlesByPriority(articles)
  return filterArticlesByCategory(sorted, category).slice(0, FEATURED_ARTICLE_LIMIT)
}

export function initialChar(value, fallback = '医') {
  return String(value || fallback).trim().slice(0, 1) || fallback
}

export function formatShortDate(value) {
  const text = String(value || '').trim()
  return text ? text.slice(0, 10) : '—'
}

export function buildBookingTarget({ dept = null, doctor = null } = {}) {
  const query = new URLSearchParams()
  if (doctor) {
    if (doctor.deptId != null) query.set('deptId', String(doctor.deptId))
    if (doctor.deptName) query.set('deptName', doctor.deptName)
    if (doctor.name) query.set('doctorName', doctor.name)
  } else if (dept) {
    if (dept.id != null) query.set('deptId', String(dept.id))
    if (dept.name) query.set('deptName', dept.name)
  }
  const qs = query.toString()
  return qs ? `/patient/booking?${qs}` : '/patient/booking'
}

export function useImageFallback(fallbackSrc) {
  return (event) => {
    const img = event?.target
    if (!img || img.dataset.fallbackApplied === '1') {
      return
    }
    img.dataset.fallbackApplied = '1'
    img.src = fallbackSrc
  }
}
