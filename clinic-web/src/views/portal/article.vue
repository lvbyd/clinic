<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { publicPortalApi } from '../../api/publicPortal'
import { goBackToPortal, hasHistoryBackTo } from '../../utils/portalScroll'
import AppEmptyState from '../../components/AppEmptyState.vue'
import clinicEmblem from '../../assets/images/clinic-emblem.svg'
import { resolveArticleCoverUrl } from '../../utils/articleCover'

const route = useRoute()
const router = useRouter()
const loading = ref(true)
const failed = ref(false)
const article = ref(null)

const cover = computed(() => resolveArticleCoverUrl(article.value || {}))

async function load() {
  loading.value = true
  failed.value = false
  try {
    article.value = await publicPortalApi.article(route.params.id)
  } catch {
    article.value = null
    failed.value = true
  } finally {
    loading.value = false
  }
}

const backInfo = computed(() => {
  if (hasHistoryBackTo('/portal/articles')) {
    return { path: '/portal/articles', label: '返回科普列表' }
  }
  return { path: '/', label: '返回门户首页' }
})

function handleBack() {
  goBackToPortal(router, backInfo.value.path)
}

onMounted(load)
</script>

<template>
  <div class="public-article-page">
    <header class="article-header">
      <router-link to="/" class="article-brand">
        <img :src="clinicEmblem" alt="" width="40" height="40" />
        <span>
          <strong>医院门户</strong>
          <small>健康科普阅读</small>
        </span>
      </router-link>
      <button type="button" class="back-link" @click="handleBack">{{ backInfo.label }}</button>
    </header>

    <main v-loading="loading" class="article-main">
      <article v-if="article">
        <figure>
          <img :src="cover" :alt="`${article.title}配图`" loading="eager" decoding="async" />
        </figure>
        <div class="article-meta">
          <span>{{ article.category || '健康科普' }}</span>
          <time>{{ String(article.publishTime || '').slice(0, 10) }}</time>
        </div>
        <h1>{{ article.title }}</h1>
        <p class="article-summary">{{ article.summary }}</p>
        <div class="article-content">{{ article.content }}</div>
        <aside>本文用于健康知识普及，仅供参考，不能替代医生面诊和个体化医疗建议。</aside>
      </article>
      <AppEmptyState
        v-else-if="!loading"
        :title="failed ? '科普文章暂时无法加载' : '未找到文章'"
        description="文章可能已下线，或您可以返回门户查看其他健康内容。"
      >
        <el-button type="primary" @click="load">重新加载</el-button>
        <el-button @click="handleBack">{{ backInfo.label }}</el-button>
      </AppEmptyState>
    </main>
  </div>
</template>

<style scoped>
.public-article-page {
  min-height: 100vh;
  color: var(--ink-primary);
  background: var(--bg-page);
}

.article-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  min-height: 68px;
  padding: 0 max(20px, calc((100% - 1120px) / 2));
  background: #fff;
  border-bottom: 1px solid var(--line);
}

.article-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  color: inherit;
  text-decoration: none;
}

.article-brand img {
  width: 40px;
  height: 40px;
}

.article-brand span {
  display: flex;
  flex-direction: column;
  line-height: 1.25;
}

.article-brand strong {
  font-size: 15px;
}

.article-brand small {
  margin-top: 3px;
  color: var(--ink-secondary);
  font-size: 12px;
}

.back-link {
  display: inline-flex;
  align-items: center;
  min-height: 40px;
  padding: 0 14px;
  color: var(--accent);
  border: 1px solid var(--line-strong);
  border-radius: var(--radius-control);
  font-size: 13px;
  font-weight: 700;
  text-decoration: none;
  background: #fff;
  cursor: pointer;
  font-family: inherit;
}

.article-main {
  width: min(820px, calc(100% - 36px));
  min-height: 420px;
  margin: 34px auto 0;
  padding: 0 0 70px;
}

article {
  padding: clamp(18px, 4vw, 38px);
  background: #fff;
  border: 1px solid var(--line);
  border-radius: var(--radius-hero);
  box-shadow: var(--shadow-card);
}

figure {
  margin: 0 0 26px;
  overflow: hidden;
  background: var(--accent-soft);
  border-radius: var(--radius-card);
}

figure img {
  display: block;
  width: 100%;
  max-height: 420px;
  object-fit: cover;
}

.article-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  color: var(--ink-secondary);
  font-size: 13px;
}

.article-meta span {
  padding: 4px 10px;
  color: var(--accent-hover);
  background: var(--accent-soft);
  border-radius: 999px;
  font-weight: 700;
}

h1 {
  margin: 18px 0 0;
  font-size: clamp(30px, 5vw, 42px);
  letter-spacing: -0.025em;
  line-height: 1.28;
}

.article-summary {
  margin: 15px 0 0;
  padding-bottom: 22px;
  color: var(--ink-secondary);
  border-bottom: 1px solid var(--line);
  font-size: 17px;
  line-height: 1.8;
}

.article-content {
  margin-top: 25px;
  font-size: 17px;
  line-height: 2;
  white-space: pre-wrap;
}

aside {
  margin-top: 34px;
  padding: 16px 18px;
  color: #7c4f17;
  background: var(--warning-soft);
  border-radius: var(--radius-card);
  line-height: 1.7;
}

@media (max-width: 600px) {
  .article-header {
    padding-inline: 14px;
  }

  .article-brand small {
    display: none;
  }

  .article-main {
    margin-top: 16px;
  }

  article {
    padding: 16px;
  }

  .article-content,
  .article-summary {
    font-size: 16px;
  }
}
</style>
