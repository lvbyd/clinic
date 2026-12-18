<script setup>
import { onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { experienceApi } from '../../api/experience'
import articleChronic from '../../assets/illustrations/article-chronic.webp'
import articleVaccine from '../../assets/illustrations/article-vaccine.webp'
import articleDiet from '../../assets/illustrations/article-diet.webp'
import articleExercise from '../../assets/illustrations/article-exercise.webp'
import AppEmptyState from '../../components/AppEmptyState.vue'

const route = useRoute()
const article = ref(null)
const loadFailed = ref(false)
function articleCover(article) {
  const title = article?.title || ''
  if (/高血压|糖尿病|慢病|指标/.test(title)) return articleChronic
  if (/流感|疫苗|发热/.test(title)) return articleVaccine
  if (/饮食|营养/.test(title)) return articleDiet
  if (/腰痛|运动|保健/.test(title)) return articleExercise
  return [articleChronic, articleVaccine, articleDiet, articleExercise][Number(article?.id || 0) % 4]
}
async function load() {
  loadFailed.value = false
  try {
    article.value = await experienceApi.article(route.params.id)
  } catch {
    article.value = null
    loadFailed.value = true
  }
}
onMounted(load)
</script>

<template>
  <article v-if="article" class="article-page">
    <figure class="article-cover">
      <img :src="articleCover(article)" :alt="`${article.title}配图`" loading="lazy" decoding="async" />
    </figure>
    <header><span>健康科普</span><h1>{{ article.title }}</h1><p>{{ article.summary }}</p><time>{{ String(article.publishTime).slice(0, 10) }}</time></header>
    <div class="content">{{ article.content }}</div>
    <aside>本文用于健康知识普及，仅供参考，不能替代医生面诊和个体化医疗建议。</aside>
  </article>
  <div v-else class="article-page">
    <AppEmptyState :title="loadFailed ? '科普文章暂时无法加载' : '正在加载科普文章'" description="可以先返回科普列表查看其他健康文章。">
      <el-button type="primary" @click="load">重新加载</el-button>
    </AppEmptyState>
  </div>
</template>

<style scoped>
.article-page { max-width: 760px; margin: 0 auto; padding: 34px 0 70px; }
.article-cover { margin:0 0 24px;overflow:hidden;background:#e8f1ff;border:1px solid var(--patient-line);border-radius:12px }
.article-cover img { display:block;width:100%;height:auto;max-height:420px;object-fit:cover }
header { margin: 34px 0; padding-bottom: 28px; border-bottom: 1px solid var(--patient-line); }
header span { color: var(--patient-teal); font-weight: 800; font-size: 12px; letter-spacing: .14em; }
h1 { margin: 12px 0; font: 700 40px/1.25 var(--patient-title-font); }
header p { color: var(--patient-muted); font-size: 17px; line-height: 1.8; }
time { color: var(--patient-muted); font-size: 13px; }
.content { white-space: pre-wrap; font-size: 17px; line-height: 2.05; }
aside { margin-top: 44px; padding: 18px 20px; color: #79521c; background: #fff6e5; border-radius: 12px; }
@media(max-width:640px){ h1{font-size:30px;} .article-page{padding-inline:16px;} }
</style>
