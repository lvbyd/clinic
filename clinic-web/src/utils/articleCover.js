import coverBooking from '../assets/illustrations/cover-booking.webp'
import coverCheckin from '../assets/illustrations/cover-checkin.webp'
import coverFollowup from '../assets/illustrations/cover-followup.webp'
import coverHoliday from '../assets/illustrations/cover-holiday.webp'
import coverHours from '../assets/illustrations/cover-hours.webp'
import coverInsurance from '../assets/illustrations/cover-insurance.webp'
import coverPharmacy from '../assets/illustrations/cover-pharmacy.webp'
import coverReport from '../assets/illustrations/cover-report.webp'
import coverSuspension from '../assets/illustrations/cover-suspension.webp'
import articleChronic from '../assets/illustrations/article-chronic.webp'
import articleVaccine from '../assets/illustrations/article-vaccine.webp'
import articleDiet from '../assets/illustrations/article-diet.webp'
import articleExercise from '../assets/illustrations/article-exercise.webp'

export const TITLE_COVER_FILES = Object.freeze({
  预约挂号流程说明: 'cover-booking.webp',
  签到与叫号说明: 'cover-checkin.webp',
  缴费取药指南: 'cover-pharmacy.webp',
  门诊时间说明: 'cover-hours.webp',
  节假日排班安排: 'cover-holiday.webp',
  停诊通知示例: 'cover-suspension.webp',
  医保结算说明: 'cover-insurance.webp',
  检查报告查询方式: 'cover-report.webp',
  健康档案与慢病随访: 'cover-followup.webp'
})

export const SCIENCE_COVER_POOL = Object.freeze([
  'article-chronic.webp',
  'article-vaccine.webp',
  'article-diet.webp',
  'article-exercise.webp'
])

export const CATEGORY_COVER_POOLS = Object.freeze({
  就医服务: ['cover-booking.webp', 'cover-checkin.webp', 'cover-pharmacy.webp'],
  门诊公告: ['cover-hours.webp', 'cover-holiday.webp', 'cover-suspension.webp'],
  便民服务: ['cover-insurance.webp', 'cover-report.webp', 'cover-followup.webp'],
  科普: SCIENCE_COVER_POOL,
  医院公告: ['cover-hours.webp', 'cover-holiday.webp', 'cover-suspension.webp']
})

const COVER_ASSETS = Object.freeze({
  'cover-booking.webp': coverBooking,
  'cover-checkin.webp': coverCheckin,
  'cover-followup.webp': coverFollowup,
  'cover-holiday.webp': coverHoliday,
  'cover-hours.webp': coverHours,
  'cover-insurance.webp': coverInsurance,
  'cover-pharmacy.webp': coverPharmacy,
  'cover-report.webp': coverReport,
  'cover-suspension.webp': coverSuspension,
  'article-chronic.webp': articleChronic,
  'article-vaccine.webp': articleVaccine,
  'article-diet.webp': articleDiet,
  'article-exercise.webp': articleExercise
})

function normalizeCoverFile(value) {
  const text = String(value || '').trim()
  if (!text) return ''
  return text.split(/[\\/]/).pop()
}

function categoryPool(category) {
  return CATEGORY_COVER_POOLS[String(category || '').trim()] || SCIENCE_COVER_POOL
}

function scienceThemeCover(title) {
  if (/饮食|营养|控盐|食谱|膳食|减脂/.test(title)) return 'article-diet.webp'
  if (/流感|疫苗|发热|呼吸道|咳嗽|哮喘/.test(title)) return 'article-vaccine.webp'
  if (/腰痛|运动|保健|锻炼|久坐|康复/.test(title)) return 'article-exercise.webp'
  if (/高血压|糖尿病|慢病|指标|血压|血糖|体检|复查|随访/.test(title)) return 'article-chronic.webp'
  return ''
}

function rotatedFile(pool, article, offset = 0) {
  const id = Number.parseInt(article?.id, 10)
  const base = Number.isFinite(id) ? Math.abs(id) : 0
  return pool[(base + offset) % pool.length]
}

export function resolveArticleCoverFile(article = {}) {
  const stored = normalizeCoverFile(article?.cover)
  if (stored && COVER_ASSETS[stored]) {
    return stored
  }

  const title = String(article?.title || '').trim()
  const exact = TITLE_COVER_FILES[title]
  if (exact) {
    return exact
  }

  if (String(article?.category || '').trim() === '科普') {
    const themed = scienceThemeCover(title)
    if (themed) {
      return themed
    }
  }

  return rotatedFile(categoryPool(article?.category), article)
}

export function resolveArticleCoverUrl(article = {}) {
  return COVER_ASSETS[resolveArticleCoverFile(article)]
}

function nextAvailableFile(article, previousFile) {
  const pool = categoryPool(article?.category)
  const alternatives = pool.filter(file => file !== previousFile)
  if (!alternatives.length) {
    return previousFile
  }
  return rotatedFile(alternatives, article)
}

/**
 * 列表渲染前为卡片分配封面：优先数据字段/标题主题，必要时仅调整当前展示，
 * 确保相邻两张卡片绝不使用同一封面，且不修改接口返回的原始数据。
 */
export function assignArticleCovers(articles = []) {
  const list = Array.isArray(articles) ? articles : []
  let previousFile = ''
  return list.map((article) => {
    let coverFile = resolveArticleCoverFile(article)
    if (coverFile === previousFile) {
      coverFile = nextAvailableFile(article, previousFile)
    }
    previousFile = coverFile
    return {
      ...article,
      coverFile,
      coverUrl: COVER_ASSETS[coverFile]
    }
  })
}
