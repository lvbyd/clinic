<script setup>
import { computed, watchEffect } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import emptyIllustration from '../../assets/illustrations/empty-state.webp'
import { useUserStore } from '../../store/user'
import { safeRedirect } from '../../utils/authRedirect'
import { normalizeTraceId } from '../../utils/apiError'
import { isErrorLocation } from '../../utils/pageError'

const props = defineProps({
  type: {
    type: String,
    default: 'notFound'
  }
})

const route = useRoute()
const router = useRouter()
const store = useUserStore()

const PAGE_COPY = {
  forbidden: {
    badge: '403',
    title: '没有访问权限',
    reason: '可能原因：当前账号权限不足，或这个页面只对特定岗位开放。'
  },
  notFound: {
    badge: '404',
    title: '这个页面不存在',
    reason: '可能原因：地址输入有误、链接已经失效，或页面内容已被移除。'
  },
  server: {
    badge: '500',
    title: '服务器暂时开小差了',
    reason: '可能原因：服务正在处理中或短暂异常，请稍后再试。'
  },
  network: {
    badge: '网络异常',
    title: '网络连接没有成功',
    reason: '可能原因：当前网络已断开、连接超时，或服务暂时无法访问。'
  }
}

const copy = computed(() => PAGE_COPY[props.type] || PAGE_COPY.notFound)
const retryPath = computed(() => {
  const value = safeRedirect(route.query.from)
  return value && !isErrorLocation(value) ? value : ''
})
const traceId = computed(() => normalizeTraceId(route.query.trace))

async function goBack() {
  if (window.history.length > 1) {
    router.back()
    return
  }
  await goHome()
}

async function goHome() {
  await router.replace(store.user ? store.homePath : '/')
}

async function reloadPage() {
  if (retryPath.value) {
    await router.replace(retryPath.value)
    return
  }
  window.location.reload()
}

async function switchAccount() {
  store.reset()
  await router.replace('/login')
}

watchEffect(() => {
  if (typeof document !== 'undefined') {
    document.title = `${copy.value.title} - 社区医院门诊`
  }
})
</script>

<template>
  <main class="error-page">
    <section class="error-card" :aria-labelledby="`error-title-${props.type}`">
      <div class="illustration-wrap" aria-hidden="true">
        <img :src="emptyIllustration" alt="" decoding="async" />
      </div>

      <div class="error-copy">
        <span class="error-badge">{{ copy.badge }}</span>
        <p class="eyebrow">页面暂时无法打开</p>
        <h1 :id="`error-title-${props.type}`">{{ copy.title }}</h1>
        <p class="reason">{{ copy.reason }}</p>
        <p v-if="props.type === 'server' && traceId" class="trace">
          报障时可提供错误编号：<strong>{{ traceId }}</strong>
        </p>
      </div>

      <div class="error-actions">
        <el-button @click="goBack">返回上一页</el-button>
        <el-button @click="goHome">回到首页</el-button>
        <el-button type="primary" @click="reloadPage">重新加载</el-button>
        <el-button
          v-if="props.type === 'forbidden'"
          type="primary"
          plain
          @click="switchAccount"
        >
          切换账号登录
        </el-button>
      </div>
    </section>
  </main>
</template>

<style scoped>
.error-page {
  min-height: 100vh;
  display: grid;
  place-items: center;
  padding: 32px 20px;
  color: #17325c;
  background:
    radial-gradient(circle at 14% 18%, rgba(84, 155, 255, .18), transparent 34%),
    radial-gradient(circle at 88% 82%, rgba(64, 126, 224, .12), transparent 32%),
    #f4f8ff;
}

.error-card {
  width: min(100%, 760px);
  display: grid;
  grid-template-columns: minmax(220px, 280px) minmax(0, 1fr);
  gap: 28px 36px;
  align-items: center;
  padding: clamp(26px, 5vw, 52px);
  background: rgba(255, 255, 255, .96);
  border: 1px solid #d5e4fb;
  border-radius: 24px;
  box-shadow: 0 24px 70px rgba(35, 83, 149, .14);
}

.illustration-wrap {
  display: grid;
  place-items: center;
  min-height: 230px;
  background: linear-gradient(145deg, #edf5ff, #f8fbff);
  border: 1px solid #dceaff;
  border-radius: 20px;
}

.illustration-wrap img {
  display: block;
  width: min(100%, 230px);
  height: auto;
  object-fit: contain;
}

.error-copy {
  min-width: 0;
}

.error-badge {
  display: inline-flex;
  align-items: center;
  min-height: 30px;
  padding: 4px 11px;
  color: #155ebc;
  background: #eaf3ff;
  border: 1px solid #c7dcfb;
  border-radius: 999px;
  font-size: 13px;
  font-weight: 800;
  letter-spacing: .04em;
}

.eyebrow {
  margin: 18px 0 6px;
  color: #6380a8;
  font-size: 13px;
  font-weight: 700;
  letter-spacing: .08em;
}

h1 {
  margin: 0;
  color: #16345f;
  font-size: clamp(28px, 4vw, 38px);
  line-height: 1.2;
}

.reason {
  margin: 16px 0 0;
  color: #5d708b;
  font-size: 15px;
  line-height: 1.75;
}

.trace {
  margin: 14px 0 0;
  padding: 10px 12px;
  color: #476180;
  background: #f2f7ff;
  border-radius: 10px;
  font-size: 13px;
  word-break: break-all;
}

.trace strong {
  color: #164f9d;
}

.error-actions {
  grid-column: 1 / -1;
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 10px;
  padding-top: 4px;
}

.error-actions :deep(.el-button) {
  min-width: 124px;
  min-height: 42px;
  margin-left: 0;
  border-radius: 10px;
}

@media (max-width: 680px) {
  .error-page {
    align-items: start;
    padding: 18px 14px;
  }

  .error-card {
    grid-template-columns: 1fr;
    gap: 18px;
    padding: 24px 20px 28px;
  }

  .illustration-wrap {
    min-height: 170px;
  }

  .illustration-wrap img {
    width: min(68vw, 190px);
  }

  .error-copy {
    text-align: center;
  }

  .error-actions {
    display: grid;
    grid-template-columns: 1fr 1fr;
  }

  .error-actions :deep(.el-button) {
    width: 100%;
  }
}
</style>
