<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { publicPortalApi } from '../../api/publicPortal'
import { goBackToPortal, restorePortalScroll } from '../../utils/portalScroll'
import PortalShell from '../../components/PortalShell.vue'
import ArticlePreviewDialog from '../../components/ArticlePreviewDialog.vue'
import AppEmptyState from '../../components/AppEmptyState.vue'
import {
  ARTICLE_CATEGORIES,
  buildArticleQueryParams,
  filterArticlesByCategory,
  formatShortDate,
  sortArticlesByPriority
} from './portalRules'
import { assignArticleCovers } from '../../utils/articleCover'

const PAGE_SIZE = 6

const route = useRoute()
const router = useRouter()

const hospital = ref(null)
const articles = ref([])
const loading = ref(true)
const error = ref(false)
const activeCategory = ref('全部')
const visibleCount = ref(PAGE_SIZE)
const selectedArticle = ref(null)
const articleDialogVisible = ref(false)

const sortedArticles = computed(() => sortArticlesByPriority(articles.value))

const filteredArticles = computed(() =>
  filterArticlesByCategory(sortedArticles.value, activeCategory.value)
)

const pagedArticles = computed(() =>
  assignArticleCovers(filteredArticles.value.slice(0, visibleCount.value))
)
const hasMore = computed(() => filteredArticles.value.length > visibleCount.value)

let articleReqSeq = 0

async function loadArticles(category = activeCategory.value) {
  const reqId = ++articleReqSeq
  loading.value = true
  error.value = false
  try {
    const params = buildArticleQueryParams(category)
    const data = await publicPortalApi.articles({ params })
    if (reqId !== articleReqSeq) return
    articles.value = Array.isArray(data) ? data : []
  } catch {
    if (reqId !== articleReqSeq) return
    articles.value = []
    error.value = true
  } finally {
    if (reqId === articleReqSeq) {
      loading.value = false
    }
  }
}

function selectCategory(tab) {
  if (activeCategory.value === tab && !error.value) return
  activeCategory.value = tab
  visibleCount.value = PAGE_SIZE
  loadArticles(tab)
}

watch(activeCategory, () => {
  visibleCount.value = PAGE_SIZE
})

function loadMore() {
  visibleCount.value += PAGE_SIZE
}

function openArticle(article) {
  selectedArticle.value = article
  articleDialogVisible.value = true
}

async function loadData() {
  loading.value = true
  error.value = false
  const [hospitalResult] = await Promise.allSettled([
    publicPortalApi.hospital(),
    loadArticles(activeCategory.value)
  ])
  hospital.value = hospitalResult.status === 'fulfilled' ? hospitalResult.value : null
}

onMounted(async () => {
  await loadData()
  await restorePortalScroll(route.fullPath)
})
</script>

<template>
  <PortalShell :hospital="hospital">
    <div class="subpage">
      <section class="subpage-hero">
        <div class="container">
          <nav class="breadcrumb" aria-label="面包屑导航">
            <router-link to="/">首页</router-link>
            <span aria-hidden="true">/</span>
            <span>健康科普</span>
          </nav>
          <div class="hero-row">
            <div>
              <h1>健康科普与服务动态</h1>
              <p>当前展示 {{ filteredArticles.length }} 篇已发布内容，点击文章即可阅读完整正文。</p>
            </div>
            <button type="button" class="back-btn" @click="goBackToPortal(router, '/')">← 返回首页</button>
          </div>
        </div>
      </section>

      <section class="container content-area">
        <div class="category-tabs" role="tablist" aria-label="文章分类筛选">
          <button
            v-for="tab in ARTICLE_CATEGORIES"
            :key="tab"
            type="button"
            role="tab"
            :aria-selected="activeCategory === tab"
            :class="{ active: activeCategory === tab }"
            @click="selectCategory(tab)"
          >
            {{ tab }}
          </button>
        </div>

        <div v-if="loading && !articles.length" class="state-box">
          <el-skeleton :rows="5" animated />
        </div>
        <div v-else-if="error" class="state-box">
          <AppEmptyState title="科普文章加载失败" description="请检查网络后点击重试。">
            <el-button type="primary" @click="loadArticles(activeCategory)">重试</el-button>
          </AppEmptyState>
        </div>
        <template v-else-if="pagedArticles.length">
          <div class="article-grid">
            <button
              v-for="article in pagedArticles"
              :key="article.id"
              type="button"
              class="article-card"
              @click="openArticle(article)"
            >
              <img
                :src="article.coverUrl"
                :alt="`${article.title}配图`"
                loading="lazy"
                decoding="async"
              />
              <div class="article-body">
                <div class="article-meta">
                  <span class="article-labels">
                    <span class="article-tag">{{ article.category || '科普' }}</span>
                    <span v-if="article.isTop === 1" class="pinned-tag">置顶</span>
                  </span>
                  <time>{{ formatShortDate(article.publishTime) }}</time>
                </div>
                <strong>{{ article.title }}</strong>
                <small>{{ article.summary || '点击查看完整内容' }}</small>
                <em>阅读全文 →</em>
              </div>
            </button>
          </div>

          <div v-if="hasMore" class="load-more-wrap">
            <el-button size="large" @click="loadMore">
              加载更多（剩余 {{ filteredArticles.length - pagedArticles.length }} 篇）
            </el-button>
          </div>
        </template>
        <div v-else class="state-box">
          <AppEmptyState
            compact
            :title="activeCategory === '全部' ? '暂无已发布文章' : `「${activeCategory}」分类暂无内容`"
            :description="activeCategory === '全部' ? '文章发布后会展示在这里。' : '可切换其他分类浏览更多内容。'"
          />
        </div>
      </section>
    </div>
    <ArticlePreviewDialog
      v-model="articleDialogVisible"
      :article="selectedArticle"
      :load-detail="publicPortalApi.article"
    />
  </PortalShell>
</template>

<style scoped>
.container {
  width: min(1200px, calc(100% - 40px));
  margin-inline: auto;
}

.subpage-hero {
  background: linear-gradient(135deg, #f0f5fc 0%, #e7f0ff 100%);
  border-bottom: 1px solid var(--line);
  padding: 28px 0 32px;
}

.breadcrumb {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--ink-muted);
  font-size: 13px;
}

.breadcrumb a {
  color: var(--accent);
  text-decoration: none;
}

.hero-row {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-top: 12px;
}

.hero-row h1 {
  margin: 0;
  color: var(--ink-primary);
  font-size: clamp(26px, 3vw, 34px);
  font-weight: 750;
}

.hero-row p {
  margin: 8px 0 0;
  color: var(--ink-secondary);
  font-size: 14px;
  line-height: 1.6;
}

.back-btn {
  display: inline-flex;
  align-items: center;
  min-height: 44px;
  padding: 0 16px;
  color: var(--accent);
  background: #fff;
  border: 1px solid var(--line-strong);
  border-radius: var(--radius-control);
  font-size: 14px;
  font-weight: 600;
  text-decoration: none;
  white-space: nowrap;
  cursor: pointer;
  font: inherit;
}

.back-btn:hover {
  border-color: var(--accent);
  background: var(--accent-soft);
}

.content-area {
  margin-top: 24px;
}

.category-tabs {
  display: flex;
  flex-wrap: nowrap;
  gap: 8px;
  margin-bottom: 18px;
  padding-bottom: 6px;
  overflow-x: auto;
}

.category-tabs button {
  flex: 0 0 auto;
  min-height: 40px;
  padding: 0 16px;
  color: var(--ink-secondary);
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 999px;
  cursor: pointer;
  font: inherit;
  font-size: 13px;
  font-weight: 600;
  white-space: nowrap;
}

.category-tabs button.active {
  color: #fff;
  background: var(--accent);
  border-color: var(--accent);
}

.article-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
}

.article-card {
  display: flex;
  width: 100%;
  padding: 0;
  flex-direction: column;
  overflow: hidden;
  color: inherit;
  text-align: left;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  box-shadow: var(--shadow-card);
  cursor: pointer;
  font: inherit;
  text-decoration: none;
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}

.article-card:hover,
.article-card:focus-visible {
  transform: translateY(-2px);
  box-shadow: var(--shadow-lift);
}

.article-card:focus-visible {
  outline: 3px solid rgba(22, 119, 255, 0.28);
  outline-offset: 3px;
}

.article-card img {
  display: block;
  width: 100%;
  aspect-ratio: 16 / 9;
  object-fit: cover;
}

.article-body {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 8px;
  padding: 15px 16px 17px;
}

.article-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.article-labels {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.article-tag {
  padding: 2px 9px;
  color: var(--accent-hover);
  background: var(--accent-soft);
  border-radius: 999px;
  font-size: 11px;
  font-weight: 650;
}

.pinned-tag {
  padding: 2px 7px;
  color: #a35414;
  background: var(--warning-soft);
  border-radius: 999px;
  font-size: 11px;
  font-weight: 700;
}

.article-meta time {
  color: var(--ink-muted);
  font-size: 12px;
}

.article-body strong {
  color: var(--ink-primary);
  font-size: 16px;
  line-height: 1.45;
}

.article-body small {
  display: -webkit-box;
  overflow: hidden;
  color: var(--ink-secondary);
  font-size: 13px;
  line-height: 1.6;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 3;
}

.article-body em {
  margin-top: auto;
  padding-top: 8px;
  color: var(--accent);
  font-size: 13px;
  font-style: normal;
  font-weight: 650;
}

.load-more-wrap {
  display: flex;
  justify-content: center;
  margin-top: 24px;
}

.load-more-wrap :deep(.el-button) {
  min-height: 44px;
  padding-inline: 28px;
}

.state-box {
  padding: 20px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
}

@media (max-width: 1199px) {
  .article-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 767px) {
  .container {
    width: calc(100% - 32px);
  }

  .hero-row {
    flex-direction: column;
    align-items: flex-start;
  }

  .category-tabs button {
    min-height: 44px;
  }

  .article-grid {
    grid-template-columns: 1fr;
  }
}
</style>
