<script setup>
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'

const props = defineProps({
  modelValue: {
    type: Boolean,
    default: false
  },
  article: {
    type: Object,
    default: null
  },
  loadDetail: {
    type: Function,
    default: null
  },
  eyebrow: {
    type: String,
    default: ''
  }
})

const emit = defineEmits(['update:modelValue'])

const detail = ref(null)
const loading = ref(false)
const error = ref('')
const scrollContent = ref(null)
let requestSequence = 0
let scrollSnapshot = null

const dialogVisible = computed({
  get: () => props.modelValue,
  set: value => emit('update:modelValue', value)
})

const article = computed(() => ({
  ...(props.article || {}),
  ...(detail.value || {})
}))

const contextLabel = computed(() => {
  if (props.eyebrow) return props.eyebrow
  const category = String(article.value.category || '').trim()
  return category === '门诊公告' || category === '医院公告'
    ? '医院公告'
    : '服务动态'
})

const publishDate = computed(() => {
  const value = String(article.value.publishTime || '').trim()
  return value ? value.replace('T', ' ').slice(0, 10) : ''
})

const paragraphs = computed(() => {
  const content = String(article.value.content || '').replace(/\r\n/g, '\n').trim()
  if (!content) return []
  return content.split(/\n+/).map(item => item.trim()).filter(Boolean)
})

function lockBodyScroll() {
  if (scrollSnapshot || typeof window === 'undefined') return
  const body = document.body
  const html = document.documentElement
  const scrollbarWidth = Math.max(0, window.innerWidth - html.clientWidth)
  scrollSnapshot = {
    scrollY: window.scrollY,
    bodyOverflow: body.style.overflow,
    bodyPosition: body.style.position,
    bodyTop: body.style.top,
    bodyLeft: body.style.left,
    bodyRight: body.style.right,
    bodyWidth: body.style.width,
    bodyPaddingRight: body.style.paddingRight
  }
  body.style.overflow = 'hidden'
  body.style.position = 'fixed'
  body.style.top = `-${scrollSnapshot.scrollY}px`
  body.style.left = '0'
  body.style.right = '0'
  body.style.width = '100%'
  if (scrollbarWidth) {
    body.style.paddingRight = `${scrollbarWidth}px`
  }
}

function restoreBodyScroll() {
  if (!scrollSnapshot || typeof window === 'undefined') return
  const snapshot = scrollSnapshot
  const body = document.body
  body.style.overflow = snapshot.bodyOverflow
  body.style.position = snapshot.bodyPosition
  body.style.top = snapshot.bodyTop
  body.style.left = snapshot.bodyLeft
  body.style.right = snapshot.bodyRight
  body.style.width = snapshot.bodyWidth
  body.style.paddingRight = snapshot.bodyPaddingRight
  scrollSnapshot = null
  window.scrollTo(0, snapshot.scrollY)
}

async function loadCurrentDetail() {
  const requestId = ++requestSequence
  detail.value = null
  error.value = ''

  if (!props.article?.id) {
    loading.value = false
    return
  }
  if (props.article.content) {
    loading.value = false
    return
  }
  if (!props.loadDetail) {
    loading.value = false
    error.value = '暂时无法读取文章正文，请稍后重试。'
    return
  }

  loading.value = true
  try {
    const result = await props.loadDetail(props.article.id)
    if (requestId !== requestSequence || !props.modelValue) return
    detail.value = result && typeof result === 'object' ? result : null
  } catch {
    if (requestId !== requestSequence || !props.modelValue) return
    error.value = '文章正文加载失败，请检查网络后重试。'
  } finally {
    if (requestId === requestSequence) {
      loading.value = false
    }
  }
}

function closeDialog() {
  emit('update:modelValue', false)
}

function retryLoad() {
  loadCurrentDetail()
}

function handleClosed() {
  requestSequence += 1
  loading.value = false
  detail.value = null
  error.value = ''
  restoreBodyScroll()
}

watch(
  [() => props.modelValue, () => props.article?.id],
  async ([visible]) => {
    if (!visible) {
      requestSequence += 1
      return
    }
    lockBodyScroll()
    await loadCurrentDetail()
    await nextTick()
    scrollContent.value?.scrollTo({ top: 0 })
  }
)

onBeforeUnmount(() => {
  requestSequence += 1
  restoreBodyScroll()
})
</script>

<template>
  <el-dialog
    v-model="dialogVisible"
    class="article-preview-dialog"
    modal-class="article-preview-overlay"
    :title="article.title || '文章详情'"
    width="min(720px, calc(100vw - 16px))"
    top="5vh"
    append-to-body
    :show-close="false"
    :lock-scroll="false"
    :close-on-click-modal="true"
    :close-on-press-escape="true"
    @closed="handleClosed"
  >
    <template #header>
      <div class="article-dialog-topline">
        <span class="article-dialog-kicker">{{ contextLabel }}</span>
        <span class="article-dialog-meta">
          <span class="article-dialog-category">{{ article.category || '健康科普' }}</span>
          <time v-if="publishDate">{{ publishDate }}</time>
        </span>
        <button
          type="button"
          class="article-dialog-close"
          aria-label="关闭文章弹窗"
          @click="closeDialog"
        >
          <svg viewBox="0 0 24 24" aria-hidden="true">
            <path d="M6 6l12 12M18 6 6 18" />
          </svg>
        </button>
      </div>
    </template>

    <div class="article-dialog-shell">
      <div ref="scrollContent" class="article-dialog-scroll" tabindex="0">
        <h2 class="article-dialog-title">{{ article.title || '文章详情' }}</h2>
        <p v-if="article.summary" class="article-dialog-summary">{{ article.summary }}</p>

        <div v-if="loading" class="article-dialog-loading" aria-live="polite">
          <span></span>
          <span></span>
          <span></span>
          <p>正在加载完整正文…</p>
        </div>
        <div v-else-if="error" class="article-dialog-error" role="alert">
          <strong>正文暂时不可用</strong>
          <p>{{ error }}</p>
          <el-button @click="retryLoad">重新加载</el-button>
        </div>
        <div v-else-if="paragraphs.length" class="article-dialog-content">
          <p v-for="(paragraph, index) in paragraphs" :key="index">{{ paragraph }}</p>
        </div>
        <p v-else class="article-dialog-empty">暂无正文内容。</p>
      </div>

      <div class="article-dialog-footer">
        <el-button type="primary" size="large" @click="closeDialog">我知道了</el-button>
      </div>
    </div>
  </el-dialog>
</template>

<style>
.article-preview-overlay {
  background: rgba(8, 27, 54, 0.48);
}

.article-preview-dialog.el-dialog {
  display: flex;
  max-height: 90vh;
  margin-bottom: 0;
  padding: 0;
  overflow: hidden;
  flex-direction: column;
  background: #fff;
  border-radius: 20px;
  box-shadow: 0 28px 80px rgba(7, 35, 76, 0.24);
}

.article-preview-dialog .el-dialog__header {
  margin: 0;
  padding: 18px 22px 14px;
  border-bottom: 1px solid #e7eef8;
}

.article-preview-dialog .el-dialog__body {
  min-height: 0;
  padding: 0;
  flex: 1;
}

.article-dialog-topline {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  gap: 12px;
  align-items: center;
}

.article-dialog-kicker {
  color: #0b5cad;
  font-size: 13px;
  font-weight: 750;
  letter-spacing: 0.04em;
}

.article-dialog-meta {
  display: flex;
  min-width: 0;
  flex-wrap: wrap;
  gap: 8px 10px;
  align-items: center;
  color: #6b7c93;
  font-size: 12px;
}

.article-dialog-category {
  padding: 4px 10px;
  color: #0b5cad;
  background: #eaf3ff;
  border-radius: 999px;
  font-weight: 700;
}

.article-dialog-close {
  display: inline-grid;
  width: 40px;
  height: 40px;
  padding: 0;
  color: #52667f;
  background: #f4f8fd;
  border: 1px solid #dce8f7;
  border-radius: 50%;
  cursor: pointer;
  place-items: center;
}

.article-dialog-close:hover {
  color: #0b5cad;
  background: #eaf3ff;
  border-color: #b9d4f8;
}

.article-dialog-close:focus-visible,
.article-dialog-scroll:focus-visible {
  outline: 3px solid rgba(22, 119, 255, 0.28);
  outline-offset: 2px;
}

.article-dialog-close svg {
  width: 20px;
  height: 20px;
  fill: none;
  stroke: currentColor;
  stroke-linecap: round;
  stroke-width: 1.8;
}

.article-dialog-shell {
  display: flex;
  max-height: calc(90vh - 73px);
  min-height: 0;
  flex-direction: column;
}

.article-dialog-scroll {
  min-height: 0;
  padding: 22px 26px 18px;
  overflow-y: auto;
  overscroll-behavior: contain;
  scrollbar-color: #a9c4e7 #edf4fc;
  scrollbar-width: thin;
}

.article-dialog-title {
  margin: 0;
  color: #102b4e;
  font-size: clamp(24px, 4vw, 31px);
  font-weight: 760;
  letter-spacing: -0.025em;
  line-height: 1.35;
}

.article-dialog-summary {
  margin: 16px 0 0;
  padding: 14px 16px;
  color: #315675;
  background: #edf6ff;
  border: 1px solid #d6e8fb;
  border-radius: 12px;
  font-size: 15px;
  line-height: 1.75;
}

.article-dialog-content {
  max-width: 68ch;
  margin-top: 20px;
  color: #253b55;
  font-size: 16px;
  line-height: 1.95;
}

.article-dialog-content p {
  margin: 0;
  overflow-wrap: anywhere;
}

.article-dialog-content p + p {
  margin-top: 14px;
}

.article-dialog-loading {
  display: grid;
  gap: 12px;
  margin-top: 22px;
}

.article-dialog-loading span {
  display: block;
  height: 14px;
  background: #e9f1fb;
  border-radius: 999px;
  animation: article-dialog-pulse 1.1s ease-in-out infinite alternate;
}

.article-dialog-loading span:nth-child(2) {
  width: 92%;
  animation-delay: 0.12s;
}

.article-dialog-loading span:nth-child(3) {
  width: 78%;
  animation-delay: 0.24s;
}

.article-dialog-loading p,
.article-dialog-empty {
  margin: 4px 0 0;
  color: #6b7c93;
  font-size: 14px;
}

.article-dialog-error {
  margin-top: 20px;
  padding: 18px;
  background: #fff7eb;
  border: 1px solid #f0dcb9;
  border-radius: 12px;
}

.article-dialog-error strong {
  color: #6f4517;
  font-size: 15px;
}

.article-dialog-error p {
  margin: 5px 0 14px;
  color: #735b3d;
  line-height: 1.6;
}

.article-dialog-footer {
  display: flex;
  justify-content: flex-end;
  padding: 15px 24px 19px;
  background: #fff;
  border-top: 1px solid #e7eef8;
}

.article-dialog-footer .el-button {
  min-width: 120px;
  min-height: 44px;
  border-radius: 10px;
  font-weight: 700;
}

@keyframes article-dialog-pulse {
  to {
    opacity: 0.48;
  }
}

@media (max-width: 600px) {
  .article-preview-dialog.el-dialog {
    max-height: calc(100dvh - 16px);
    margin-top: 8px !important;
    border-radius: 18px;
  }

  .article-preview-dialog .el-dialog__header {
    padding: 15px 16px 12px;
  }

  .article-dialog-shell {
    max-height: calc(100dvh - 111px);
  }

  .article-dialog-topline {
    gap: 8px;
  }

  .article-dialog-scroll {
    padding: 18px 18px 14px;
  }

  .article-dialog-title {
    font-size: 24px;
  }

  .article-dialog-summary {
    margin-top: 13px;
    padding: 12px 13px;
    font-size: 14px;
  }

  .article-dialog-content {
    margin-top: 17px;
    font-size: 16px;
    line-height: 1.85;
  }

  .article-dialog-footer {
    padding: 12px 16px 15px;
  }

  .article-dialog-footer .el-button {
    width: 100%;
    min-height: 46px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .article-dialog-loading span {
    animation: none;
  }
}
</style>
