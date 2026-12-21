import { nextTick } from 'vue'

/**
 * 门户异步列表页滚动位置恢复工具。
 * - 使用内存态记录（不落 localStorage/sessionStorage），保证直接刷新（F5）始终回到顶部。
 * - 配合 Vue Router 的 scrollBehavior：仅在浏览器后退/前进（savedPosition 存在）
 *   或页面返回按钮调用 router.back() 时触发恢复；首次进入、登录回跳、子页间正向切换均回顶部。
 * - 各列表页/首页在异步接口数据渲染完成后调用 restorePortalScroll，避免 DOM 高度未撑开导致偏移。
 */
// 首页会并发加载医院、科室、医生、文章等接口；慢网下给足 30 秒，避免数据刚返回时待恢复位置已过期。
export const RESTORE_TTL_MS = 30000

let pendingRestore = null

export function markPendingRestore(fullPath, position) {
  if (!fullPath || !position || typeof position.top !== 'number') {
    pendingRestore = null
    return
  }
  pendingRestore = {
    fullPath,
    top: Math.max(0, position.top),
    left: Math.max(0, position.left || 0),
    expiresAt: Date.now() + RESTORE_TTL_MS
  }
}

export function clearPendingRestore() {
  pendingRestore = null
}

function consumePendingRestore(fullPath) {
  if (!pendingRestore) {
    return null
  }
  if (Date.now() > pendingRestore.expiresAt) {
    pendingRestore = null
    return null
  }
  if (pendingRestore.fullPath !== fullPath) {
    return null
  }
  const target = pendingRestore
  pendingRestore = null
  return target
}

function waitAnimationFrame() {
  return new Promise(resolve => requestAnimationFrame(resolve))
}

export async function restorePortalScroll(fullPath, { onBeforeRestore } = {}) {
  const target = consumePendingRestore(fullPath)
  if (!target) {
    return false
  }
  await nextTick()
  await waitAnimationFrame()
  await waitAnimationFrame()
  if (typeof onBeforeRestore === 'function') {
    onBeforeRestore(target.top)
  }
  window.scrollTo({ top: target.top, left: target.left, behavior: 'auto' })
  await waitAnimationFrame()
  // 二次校对，避免异步布局微调导致差值偏移
  if (Math.abs(window.scrollY - target.top) > 2) {
    window.scrollTo({ top: target.top, left: target.left, behavior: 'auto' })
  }
  return true
}

export function hasHistoryBackTo(pathPrefix) {
  const back = window.history.state?.back
  if (typeof back !== 'string') {
    return false
  }
  const cleanBack = back.split('?')[0].split('#')[0]
  return cleanBack === pathPrefix
}

export function goBackToPortal(router, fallbackPath = '/') {
  if (hasHistoryBackTo(fallbackPath)) {
    router.back()
    return
  }
  router.push(fallbackPath)
}
