export const ARTICLE_CATEGORIES = ['全部', '就医服务', '科普', '门诊公告', '便民服务']

/**
 * 构建公开文章列表接口查询参数（与后端 GET /api/public/articles?category= 对齐）。
 * 选择「全部」时不传 category 参数，返回所有已发布且未过期的分类内容。
 */
export function buildArticleQueryParams(category) {
  const value = String(category || '').trim()
  if (!value || value === '全部') {
    return {}
  }
  return { category: value }
}

/**
 * 统一按分类过滤文章列表（供首页与科普子页共用）。
 */
export function filterArticlesByCategory(articles = [], category = '全部') {
  const list = Array.isArray(articles) ? articles : []
  const value = String(category || '').trim()
  if (!value || value === '全部') {
    return list
  }
  return list.filter(item => item && item.category === value)
}
