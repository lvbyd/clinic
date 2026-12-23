<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { usePatientStore } from '../../store/patient'
import { aiApi, streamAiChat } from '../../api/ai'
import { extractDepartmentRecommendations, renderSafeMarkdown } from '../../utils/safeMarkdown'
import bubuAvatar from '../../assets/illustrations/bubu-doctor-avatar.jpg'

const router = useRouter()
const route = useRoute()
const patientStore = usePatientStore()
const healthState = ref('loading')
const health = ref(null)
const conversations = ref([])
const historyLoading = ref(false)
const historyError = ref(false)
const currentConversationId = ref(null)
const messages = ref([])
const input = ref('')
const streaming = ref(false)
const historyOpen = ref(false)
const messageScroll = ref()
let abortController = null
let conversationSelectionVersion = 0
let historyRequestVersion = 0

const quickQuestions = [
  '解读我最近的检查报告',
  '我该挂哪个科？',
  '我的药怎么吃？',
  '我还有哪些费用没缴？',
  '明天内科还有号吗？'
]

const configured = computed(() =>
  healthState.value === 'ready'
  && health.value?.enabled === true
  && health.value?.keyConfigured === true
  && health.value?.configured !== false
)

const statusCopy = computed(() => {
  if (healthState.value === 'loading') return '正在确认布布导诊助手状态…'
  if (healthState.value === 'error') return '暂时无法确认布布导诊助手配置状态，请稍后重试。'
  if (!health.value?.enabled) return '布布导诊助手当前已关闭，其他患者功能不受影响。'
  if (!health.value?.keyConfigured) return '布布导诊助手尚未配置，请联系管理员。'
  return ''
})

function patientParams() {
  const id = Number(patientStore.selectedPatientId || localStorage.getItem('clinic_selected_patient'))
  return id ? { patientId: id } : {}
}

async function loadHealth() {
  try {
    health.value = await aiApi.health()
    healthState.value = 'ready'
  } catch {
    health.value = null
    healthState.value = 'error'
  }
}

async function loadConversations() {
  const patientId = Number(patientStore.selectedPatientId || localStorage.getItem('clinic_selected_patient')) || null
  const requestVersion = ++historyRequestVersion
  historyLoading.value = true
  try {
    const data = await aiApi.conversations({ page: 1, size: 50, ...(patientId ? { patientId } : {}) })
    if (requestVersion !== historyRequestVersion) return null
    conversations.value = data?.records || []
    historyError.value = false
    return patientId
  } catch (error) {
    if (requestVersion !== historyRequestVersion) return null
    historyError.value = true
    ElMessage.error(error?.message || '历史会话加载失败，请重试')
    return null
  } finally {
    if (requestVersion === historyRequestVersion) historyLoading.value = false
  }
}

function resetMessages() {
  messages.value = []
  input.value = ''
}

function sessionIdFromRoute() {
  const value = Array.isArray(route.query.sessionId)
    ? route.query.sessionId[0]
    : route.query.sessionId
  const id = Number(value)
  return Number.isSafeInteger(id) && id > 0 ? id : null
}

async function clearSessionRoute() {
  if (route.query.sessionId === undefined) return
  await router.replace({ name: 'PatientAi' })
}

function newConversation({ updateRoute = true } = {}) {
  if (abortController) {
    abortController.abort()
    abortController = null
  }
  streaming.value = false
  conversationSelectionVersion++
  currentConversationId.value = null
  resetMessages()
  historyOpen.value = false
  if (updateRoute) clearSessionRoute()
}

async function selectConversation(item, { updateRoute = true } = {}) {
  if (streaming.value) return
  const conversationId = Number(item.id)
  if (!Number.isSafeInteger(conversationId) || conversationId <= 0) return
  const selectionVersion = ++conversationSelectionVersion
  const patientId = Number(patientStore.selectedPatientId || localStorage.getItem('clinic_selected_patient')) || null
  try {
    const data = await aiApi.messages(conversationId, patientId ? { patientId } : {})
    if (selectionVersion !== conversationSelectionVersion) return
    currentConversationId.value = conversationId
    messages.value = (data?.messages || [])
      .filter(message => ['user', 'assistant'].includes(message.role) && message.content)
      .map(message => ({
        id: message.id,
        role: message.role,
        content: message.content,
        streaming: false,
        toolLabel: '',
        error: '',
        stopped: false
      }))
    historyOpen.value = false
    if (updateRoute && sessionIdFromRoute() !== conversationId) {
      await router.replace({
        name: 'PatientAi',
        query: { sessionId: String(conversationId) }
      })
    }
    await scrollToBottom()
  } catch {
    if (selectionVersion === conversationSelectionVersion) {
      ElMessage.error('历史会话打开失败，请重试或从历史列表重新打开')
    }
  }
}

async function syncConversationFromRoute() {
  const sessionId = sessionIdFromRoute()
  if (!sessionId) {
    if (currentConversationId.value || messages.value.length) {
      newConversation({ updateRoute: false })
    }
    return
  }
  if (currentConversationId.value === sessionId && messages.value.length) return
  const item = conversations.value.find(conversation => Number(conversation.id) === sessionId)
  await selectConversation(item || { id: sessionId }, { updateRoute: false })
}

async function retryHistory() {
  await loadConversations()
  if (sessionIdFromRoute()) await syncConversationFromRoute()
}

async function deleteConversation(item) {
  const confirmed = await ElMessageBox.confirm(
    `确认删除会话“${item.title}”？删除后该会话消息将不再显示。`,
    '删除历史会话',
    { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' }
  ).then(() => true).catch(() => false)
  if (!confirmed || streaming.value) return
  await aiApi.deleteConversation(item.id, patientParams())
  if (currentConversationId.value === Number(item.id)) {
    newConversation()
  }
  await loadConversations()
}

async function scrollToBottom() {
  await nextTick()
  if (messageScroll.value) {
    messageScroll.value.scrollTop = messageScroll.value.scrollHeight
  }
}

async function sendMessage(question = '') {
  if (!configured.value || streaming.value) return
  const text = String(question || input.value).trim()
  if (!text) return
  if (text.length > 2000) return

  if (!question) input.value = ''
  const userMessage = {
    id: `local-user-${Date.now()}`,
    role: 'user',
    content: text
  }
  const assistant = {
    id: `local-assistant-${Date.now()}`,
    role: 'assistant',
    content: '',
    streaming: true,
    toolLabel: '',
    error: '',
    stopped: false
  }
  messages.value.push(userMessage, assistant)
  const currentAssistant = messages.value[messages.value.length - 1]
  const selectionVersion = conversationSelectionVersion
  const controller = new AbortController()
  streaming.value = true
  abortController = controller
  await scrollToBottom()

  try {
    await streamAiChat({
      message: text,
      conversationId: currentConversationId.value,
      patientId: Number(patientStore.selectedPatientId || localStorage.getItem('clinic_selected_patient')) || null,
      signal: controller.signal,
      onEvent(event, data) {
        if (selectionVersion !== conversationSelectionVersion) return
        if (event === 'conversationId') {
          const previous = currentConversationId.value
          currentConversationId.value = Number(data?.conversationId) || null
          if (!previous && currentConversationId.value && route.name === 'PatientAi') {
            router.replace({
              name: 'PatientAi',
              query: { sessionId: String(currentConversationId.value) }
            })
          }
          loadConversations()
        } else if (event === 'tool') {
          currentAssistant.toolLabel = data?.label || '正在查询相关信息…'
          scrollToBottom()
        } else if (event === 'content') {
          currentAssistant.toolLabel = ''
          currentAssistant.content += data?.delta || ''
          scrollToBottom()
        } else if (event === 'error') {
          currentAssistant.error = data?.message || '布布暂时无法回答，请稍后再试'
          currentAssistant.toolLabel = ''
        } else if (event === 'done') {
          currentAssistant.streaming = false
          currentAssistant.toolLabel = ''
        }
      }
    })
  } catch (error) {
    if (selectionVersion !== conversationSelectionVersion) return
    if (error?.name === 'AbortError') {
      currentAssistant.stopped = true
    } else {
      currentAssistant.error = error?.message || '布布暂时无法回答，请稍后再试'
    }
  } finally {
    currentAssistant.streaming = false
    currentAssistant.toolLabel = ''
    if (abortController === controller) {
      streaming.value = false
      abortController = null
    }
    await loadConversations()
    await scrollToBottom()
  }
}

function stopGeneration() {
  if (abortController) {
    abortController.abort()
  }
}

function handleEnter(event) {
  if (event.isComposing) return
  event.preventDefault()
  sendMessage()
}

function messageHtml(message) {
  return renderSafeMarkdown(message.content)
}

function recommendations(message) {
  return message.role === 'assistant' && !message.streaming
    ? extractDepartmentRecommendations(message.content)
    : []
}

function openDepartment(name) {
  router.push({ path: '/patient/booking', query: { deptName: name } })
}

watch(() => route.query.sessionId, () => {
  if (configured.value) syncConversationFromRoute()
})

watch(() => patientStore.selectedPatientId, async () => {
  newConversation({ updateRoute: false })
  await loadConversations()
  if (configured.value) await syncConversationFromRoute()
})

onMounted(async () => {
  const [healthResult] = await Promise.allSettled([loadHealth(), loadConversations()])
  if (healthResult.status === 'rejected') healthState.value = 'error'
  if (configured.value) {
    await syncConversationFromRoute()
  }
})

onBeforeUnmount(() => {
  if (abortController) abortController.abort()
})
</script>

<template>
  <section class="ai-chat-page">
    <header class="chat-heading">
      <div>
        <h1>布布导诊助手 · 陪你一步一步挂号</h1>
        <p>我是布布，你的导诊小助手。不知道挂哪个科、报告看不懂、药怎么吃、费用缴没缴，都可以问我，我陪你一步一步来。</p>
      </div>
      <button
        v-if="configured"
        type="button"
        class="mobile-history-button"
        @click="historyOpen = true"
      >
        历史会话
      </button>
    </header>

    <div v-if="healthState === 'loading'" class="assistant-state-card">
      <span class="pulse-dot" />
      <h2>正在确认布布导诊助手状态</h2>
      <p>请稍候，其他患者功能仍可正常使用。</p>
    </div>

    <div v-else-if="!configured" class="assistant-state-card unconfigured">
      <img class="state-avatar bubu-avatar" :src="bubuAvatar" alt="布布导诊助手" loading="lazy" decoding="async" />
      <h2>布布导诊助手尚未配置</h2>
      <p>{{ statusCopy }}</p>
      <small>聊天输入已停用，检查报告、挂号、缴费等患者功能不受影响。</small>
      <div class="disabled-composer" aria-label="未配置状态下停用的输入区">
        <textarea disabled placeholder="布布导诊助手尚未配置，请联系管理员" rows="2" />
        <button type="button" disabled>发送</button>
      </div>
      <button v-if="healthState === 'error'" type="button" @click="loadHealth">重新检查</button>
    </div>

    <div v-else class="chat-layout">
      <aside class="history-panel" aria-label="历史会话">
        <div class="history-head">
          <strong>历史会话</strong>
          <button type="button" @click="newConversation">＋ 新建</button>
        </div>
        <div v-if="historyError" class="history-empty history-error">
          <strong>历史会话加载失败</strong>
          <button type="button" :disabled="historyLoading" @click="retryHistory">{{ historyLoading ? '正在重试…' : '重试' }}</button>
        </div>
        <div v-else-if="conversations.length" class="history-list">
          <div
            v-for="item in conversations"
            :key="item.id"
            class="history-item"
            :class="{ active: currentConversationId === item.id }"
          >
            <button
              type="button"
              class="history-select"
              :disabled="streaming"
              @click="selectConversation(item)"
            >
              <strong>{{ item.title }}</strong>
              <time>{{ String(item.updateTime || item.createTime).replace('T', ' ').slice(0, 16) }}</time>
            </button>
            <button
              type="button"
              class="history-delete"
              :disabled="streaming"
              :aria-label="`删除会话 ${item.title}`"
              @click="deleteConversation(item)"
            >×</button>
          </div>
        </div>
        <div v-else class="history-empty">
          <img class="history-empty-avatar bubu-avatar" :src="bubuAvatar" alt="布布导诊助手" loading="lazy" decoding="async" />
          <strong>还没有历史会话</strong>
          <span>向布布发送第一条问题后，对话会自动保存在这里。</span>
        </div>
      </aside>

      <main class="chat-panel">
        <div ref="messageScroll" class="message-scroll">
          <div v-if="!messages.length" class="chat-welcome">
            <img class="welcome-avatar bubu-avatar" :src="bubuAvatar" alt="布布导诊助手" loading="lazy" decoding="async" />
            <h2>今天想了解什么健康问题？</h2>
            <p>我是布布，可以帮你解读报告、说明药品用法、查询待缴费或找到合适的科室。</p>
            <div class="quick-questions">
              <button
                v-for="question in quickQuestions"
                :key="question"
                type="button"
                @click="sendMessage(question)"
              >{{ question }}</button>
            </div>
          </div>

          <article
            v-for="message in messages"
            :key="message.id"
            class="message-row"
            :class="message.role"
          >
            <img
              v-if="message.role === 'assistant'"
              class="message-avatar bubu-avatar"
              :src="bubuAvatar"
              alt="布布导诊助手"
              loading="lazy"
              decoding="async"
            />
            <span v-else class="message-avatar" aria-hidden="true">我</span>
            <div class="message-bubble">
              <template v-if="message.role === 'user'">
                <p class="user-text">{{ message.content }}</p>
              </template>
              <template v-else>
                <div v-if="message.toolLabel" class="tool-status">
                  <span class="tool-spinner" aria-hidden="true" />
                  <span>{{ message.toolLabel }}</span>
                </div>
                <div
                  v-if="message.content"
                  class="markdown-body"
                  v-html="messageHtml(message)"
                />
                <div
                  v-else-if="message.streaming && !message.toolLabel"
                  class="typing-indicator"
                  aria-label="布布正在回答"
                >
                  <i /><i /><i />
                </div>
                <span v-if="message.streaming && message.content" class="streaming-caret" aria-hidden="true" />
                <p v-if="message.stopped" class="stopped-note">已停止生成</p>
                <div v-if="message.error" class="message-error" role="alert">
                  {{ message.error }}
                </div>
                <div v-if="recommendations(message).length" class="department-actions">
                  <button
                    v-for="name in recommendations(message)"
                    :key="name"
                    type="button"
                    @click="openDepartment(name)"
                  >
                    一键挂号 · {{ name }}
                  </button>
                </div>
              </template>
            </div>
          </article>
        </div>

        <footer class="composer">
          <div class="composer-box">
            <textarea
              v-model="input"
              maxlength="2000"
              rows="2"
              placeholder="输入健康或就医问题，按 Enter 发送，Shift + Enter 换行"
              aria-label="输入健康咨询问题"
              :disabled="streaming || !configured"
              @keydown.enter.exact="handleEnter"
            />
            <div class="composer-meta">
              <span>{{ input.length }} / 2000</span>
              <small>布布不做确诊，不调整用药；急症请立即拨打 120</small>
            </div>
          </div>
          <button
            v-if="streaming"
            type="button"
            class="stop-button"
            @click="stopGeneration"
          >
            停止生成
          </button>
          <button
            v-else
            type="button"
            class="send-button"
            :disabled="!configured || !input.trim()"
            @click="sendMessage()"
          >
            发送
          </button>
        </footer>
      </main>
    </div>

    <el-drawer
      v-model="historyOpen"
      direction="ltr"
      size="88%"
      title="历史会话"
      class="history-drawer"
    >
      <div class="drawer-history">
        <button type="button" class="drawer-new" @click="newConversation">
          ＋ 新建会话
        </button>
        <div v-if="historyError" class="history-empty history-error">
          <strong>历史会话加载失败</strong>
          <button type="button" :disabled="historyLoading" @click="retryHistory">{{ historyLoading ? '正在重试…' : '重试' }}</button>
        </div>
        <div v-else-if="conversations.length" class="history-list">
          <div
            v-for="item in conversations"
            :key="item.id"
            class="history-item"
            :class="{ active: currentConversationId === item.id }"
          >
            <button
              type="button"
              class="history-select"
              :disabled="streaming"
              @click="selectConversation(item)"
            >
              <strong>{{ item.title }}</strong>
              <time>{{ String(item.updateTime || item.createTime).replace('T', ' ').slice(0, 16) }}</time>
            </button>
            <button
              type="button"
              class="history-delete"
              :disabled="streaming"
              @click="deleteConversation(item)"
            >×</button>
          </div>
        </div>
        <div v-else class="history-empty">
          <img class="history-empty-avatar bubu-avatar" :src="bubuAvatar" alt="布布导诊助手" loading="lazy" decoding="async" />
          <strong>还没有历史会话</strong>
          <span>向布布发送第一条问题后，对话会自动保存在这里。</span>
        </div>
      </div>
    </el-drawer>
  </section>
</template>

<style scoped>
.ai-chat-page {
  max-width: 1180px;
  margin: 0 auto;
  padding: 18px 0 54px;
  color: var(--patient-ink);
}

.chat-heading {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 20px;
}

.eyebrow {
  margin: 0;
  color: var(--patient-teal);
  font-size: 12px;
  font-weight: 800;
  letter-spacing: 0.16em;
}

.chat-heading h1 {
  margin: 4px 0 7px;
  font: 700 34px/1.15 var(--patient-title-font);
}

.chat-heading p:last-child {
  max-width: 760px;
  margin: 0;
  color: var(--patient-muted);
  line-height: 1.7;
}

.assistant-state-card {
  display: flex;
  min-height: 360px;
  align-items: center;
  flex-direction: column;
  justify-content: center;
  padding: 36px 24px;
  text-align: center;
  background: var(--patient-paper);
  border: 1px solid var(--patient-line);
  border-radius: 18px;
}

.assistant-state-card h2 {
  margin: 16px 0 8px;
}

.assistant-state-card p {
  max-width: 520px;
  margin: 0;
  color: var(--patient-muted);
  line-height: 1.7;
}

.assistant-state-card small {
  margin-top: 12px;
  color: var(--patient-muted);
}

.assistant-state-card button {
  min-height: 42px;
  margin-top: 20px;
  padding: 0 20px;
  color: #fff;
  cursor: pointer;
  background: var(--patient-teal);
  border: 0;
  border-radius: 9px;
}

.state-avatar {
  width: 88px;
  height: 88px;
}

.bubu-avatar {
  display: block;
  object-fit: cover;
  object-position: center;
  background: #fff;
  border-radius: 50%;
}

.disabled-composer {
  display: flex;
  width: min(100%, 520px);
  gap: 8px;
  margin-top: 20px;
}

.disabled-composer textarea {
  min-width: 0;
  flex: 1;
  padding: 10px 12px;
  resize: none;
  background: #f5f7f6;
  border: 1px solid #d8e1df;
  border-radius: 9px;
  font: inherit;
}

.disabled-composer button {
  min-width: 72px;
  margin: 0;
  padding: 0 12px;
  opacity: 0.5;
}

.pulse-dot {
  width: 28px;
  height: 28px;
  background: var(--patient-teal);
  border: 7px solid #d8efea;
  border-radius: 50%;
}

.chat-layout {
  display: grid;
  grid-template-columns: 260px minmax(0, 1fr);
  gap: 16px;
  min-width: 0;
}

.history-panel,
.chat-panel {
  min-width: 0;
  overflow: hidden;
  background: var(--patient-paper);
  border: 1px solid var(--patient-line);
  border-radius: 16px;
}

.history-panel {
  padding: 14px;
  max-height: min(72vh, 720px);
  overflow-y: auto;
}

.history-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 4px 2px 12px;
}

.history-head button,
.mobile-history-button,
.drawer-new {
  min-height: 40px;
  padding: 0 12px;
  color: var(--patient-teal);
  cursor: pointer;
  background: #eef5ff;
  border: 1px solid #c9dcfa;
  border-radius: 8px;
  font: inherit;
  font-weight: 700;
}

.history-head button:disabled,
.history-item button:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.history-list {
  display: grid;
  gap: 7px;
}

.history-item {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 34px;
  gap: 4px;
  align-items: center;
  border: 1px solid transparent;
  border-radius: 10px;
}

.history-item.active {
  background: #eef5ff;
  border-color: #c9dcfa;
}

.history-select {
  min-width: 0;
  padding: 10px 8px 10px 10px;
  color: inherit;
  text-align: left;
  cursor: pointer;
  background: transparent;
  border: 0;
  font: inherit;
}

.history-select strong,
.history-select time {
  display: block;
}

.history-select strong {
  overflow: hidden;
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.history-select time {
  margin-top: 4px;
  color: var(--patient-muted);
  font-size: 11px;
}

.history-delete {
  width: 32px;
  height: 32px;
  color: #9a5b53;
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: 8px;
  font-size: 20px;
}

.history-delete:hover {
  background: #fff0ed;
}

.history-empty {
  display: flex;
  align-items: center;
  flex-direction: column;
  gap: 7px;
  padding: 26px 12px 30px;
  color: var(--patient-muted);
  font-size: 13px;
  line-height: 1.7;
  text-align: center;
}

.history-empty-avatar {
  width: 56px;
  height: 56px;
  margin-bottom: 4px;
  box-shadow: 0 6px 16px rgba(11, 61, 145, 0.13);
}

.history-empty strong {
  color: var(--patient-ink);
  font-size: 14px;
}

.history-empty span {
  max-width: 210px;
}

.mobile-history-button {
  display: none;
  flex: 0 0 auto;
}

.chat-panel {
  display: grid;
  grid-template-rows: minmax(0, 1fr) auto;
  height: min(72vh, 720px);
  min-height: 580px;
}

.message-scroll {
  min-width: 0;
  overflow-y: auto;
  padding: 22px;
  scroll-behavior: smooth;
}

.chat-welcome {
  display: flex;
  min-height: 100%;
  align-items: center;
  flex-direction: column;
  justify-content: center;
  padding: 28px 10px;
  text-align: center;
}

.welcome-avatar {
  width: 132px;
  height: 132px;
  box-shadow: 0 12px 30px rgba(11, 61, 145, 0.17);
}

.chat-welcome h2 {
  margin: 18px 0 8px;
}

.chat-welcome p {
  max-width: 560px;
  margin: 0;
  color: var(--patient-muted);
  line-height: 1.7;
}

.quick-questions {
  display: flex;
  max-width: 700px;
  flex-wrap: wrap;
  justify-content: center;
  gap: 9px;
  margin-top: 22px;
}

.quick-questions button {
  min-height: 42px;
  padding: 7px 14px;
  color: #285b55;
  cursor: pointer;
  background: #fff;
  border: 1px solid #cee0dc;
  border-radius: 99px;
  font: inherit;
}

.quick-questions button:hover {
  background: #eef5ff;
  border-color: var(--patient-teal);
}

.message-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  margin-bottom: 18px;
}

.message-row.user {
  flex-direction: row-reverse;
}

.message-avatar {
  display: grid;
  width: 34px;
  height: 34px;
  flex: 0 0 auto;
  place-items: center;
  color: #fff;
  background: var(--patient-teal);
  border-radius: 50%;
  font-size: 11px;
  font-weight: 800;
}

.message-row.assistant .message-avatar {
  background: #fff;
  box-shadow: 0 4px 12px rgba(11, 61, 145, 0.14);
}

.message-row.user .message-avatar {
  color: #34524e;
  background: #e5efec;
}

.message-bubble {
  min-width: 0;
  max-width: min(82%, 720px);
  padding: 12px 15px;
  overflow-wrap: anywhere;
  background: #f1f7f5;
  border-radius: 5px 15px 15px;
}

.message-row.user .message-bubble {
  color: #fff;
  background: var(--patient-teal);
  border-radius: 15px 5px 15px 15px;
}

.user-text {
  margin: 0;
  line-height: 1.7;
  white-space: pre-wrap;
}

.markdown-body {
  line-height: 1.75;
}

.markdown-body :deep(p) {
  margin: 0 0 8px;
}

.markdown-body :deep(p:last-child) {
  margin-bottom: 0;
}

.markdown-body :deep(ul),
.markdown-body :deep(ol) {
  margin: 6px 0 10px;
  padding-left: 22px;
}

.markdown-body :deep(li) {
  margin: 4px 0;
}

.markdown-body :deep(code) {
  padding: 1px 5px;
  background: #dfece8;
  border-radius: 5px;
}

.markdown-body :deep(pre) {
  max-width: 100%;
  padding: 10px;
  overflow-x: auto;
  color: #fff;
  background: #183e39;
  border-radius: 8px;
}

.tool-status {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 4px 0 8px;
  color: #46635f;
  font-size: 13px;
}

.tool-spinner {
  width: 15px;
  height: 15px;
  border: 2px solid #bdd5d0;
  border-top-color: var(--patient-teal);
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}

@keyframes spin {
  to { transform: rotate(360deg); }
}

.typing-indicator {
  display: flex;
  gap: 5px;
  padding: 4px 0;
}

.typing-indicator i {
  width: 7px;
  height: 7px;
  background: #7aa19b;
  border-radius: 50%;
  animation: blink 1.1s infinite ease-in-out;
}

.typing-indicator i:nth-child(2) { animation-delay: 0.15s; }
.typing-indicator i:nth-child(3) { animation-delay: 0.3s; }

@keyframes blink {
  50% { opacity: 0.3; transform: translateY(-2px); }
}

.streaming-caret {
  display: inline-block;
  width: 2px;
  height: 1em;
  margin-left: 3px;
  vertical-align: -0.12em;
  background: var(--patient-teal);
  animation: caret 0.8s steps(2) infinite;
}

@keyframes caret {
  50% { opacity: 0; }
}

.message-error {
  margin-top: 8px;
  padding: 9px 11px;
  color: #8d392e;
  background: #fff0ed;
  border-radius: 8px;
  font-size: 13px;
  line-height: 1.6;
}

.stopped-note {
  margin: 9px 0 0;
  color: var(--patient-muted);
  font-size: 12px;
}

.department-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
}

.department-actions button {
  min-height: 40px;
  padding: 0 14px;
  color: #fff;
  cursor: pointer;
  background: var(--patient-teal);
  border: 0;
  border-radius: 9px;
  font: inherit;
}

.composer {
  display: flex;
  align-items: flex-end;
  gap: 10px;
  padding: 12px 14px;
  background: #fff;
  border-top: 1px solid var(--patient-line);
}

.composer-box {
  min-width: 0;
  flex: 1;
}

.composer textarea {
  display: block;
  width: 100%;
  min-height: 58px;
  max-height: 130px;
  box-sizing: border-box;
  padding: 10px 12px;
  color: inherit;
  resize: vertical;
  background: #f7faf9;
  border: 1px solid #cadbd7;
  border-radius: 10px;
  font: inherit;
  line-height: 1.55;
}

.composer textarea:focus {
  background: #fff;
  border-color: var(--patient-teal);
  outline: 2px solid rgba(18, 109, 98, 0.12);
}

.composer textarea:disabled {
  cursor: not-allowed;
  opacity: 0.65;
}

.composer-meta {
  display: flex;
  justify-content: space-between;
  gap: 10px;
  margin-top: 5px;
  color: var(--patient-muted);
  font-size: 11px;
}

.send-button,
.stop-button {
  min-width: 82px;
  min-height: 46px;
  padding: 0 17px;
  cursor: pointer;
  border-radius: 10px;
  font: inherit;
  font-weight: 750;
}

.send-button {
  color: #fff;
  background: var(--patient-teal);
  border: 1px solid var(--patient-teal);
}

.send-button:disabled {
  cursor: not-allowed;
  opacity: 0.45;
}

.stop-button {
  color: #a44536;
  background: #fff5f2;
  border: 1px solid #e5b8b0;
}

.drawer-history {
  display: grid;
  gap: 12px;
}

.drawer-new {
  width: 100%;
  min-height: 44px;
}

@media (prefers-reduced-motion: reduce) {
  .tool-spinner,
  .typing-indicator i,
  .streaming-caret {
    animation: none;
  }
}

@media (max-width: 760px) {
  .ai-chat-page {
    padding-top: 12px;
  }

  .chat-heading {
    align-items: flex-start;
    flex-direction: column;
    margin-bottom: 14px;
  }

  .chat-heading h1 {
    font-size: 29px;
  }

  .mobile-history-button {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    min-height: 42px;
  }

  .chat-layout {
    display: block;
  }

  .history-panel {
    display: none;
  }

  .chat-panel {
    height: calc(100dvh - 270px);
    min-height: 520px;
  }

  .message-scroll {
    padding: 15px 12px;
  }

  .message-bubble {
    max-width: calc(100% - 44px);
  }

  .message-avatar {
    width: 32px;
    height: 32px;
  }

  .welcome-avatar {
    width: 112px;
    height: 112px;
  }

  .composer {
    padding: 10px;
  }

  .composer-meta small {
    display: none;
  }

  .send-button,
  .stop-button {
    min-width: 72px;
    min-height: 48px;
    padding: 0 12px;
  }

  .quick-questions {
    justify-content: stretch;
  }

  .quick-questions button {
    width: 100%;
    min-height: 44px;
  }
}
</style>
