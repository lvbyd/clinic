<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '../../store/user'
import { resetPatientPassword } from '../../api/auth'
import clinicEmblem from '../../assets/images/clinic-emblem.svg'
import loginVisual from '../../assets/illustrations/login.webp'

const store = useUserStore()
const route = useRoute()
const router = useRouter()
const formRef = ref()
const loading = ref(false)
const resetVisible = ref(false)
const resetting = ref(false)
const resetRef = ref()
const demoMode = import.meta.env.VITE_DEMO_MODE === 'true'

const demoAccounts = [
  {
    label: '患者演示',
    meta: '在线挂号与缴费',
    username: '13900000001',
    password: '123456'
  },
  {
    label: '医护演示',
    meta: '院内工作台',
    username: 'admin',
    password: '123456'
  }
]

const form = reactive({
  username: '',
  password: ''
})

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

const resetForm = reactive({
  realName: '',
  phone: '',
  idCard: '',
  newPassword: '',
  confirmPassword: ''
})

const resetRules = {
  realName: [{ required: true, message: '请输入建档姓名', trigger: 'blur' }],
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1\d{10}$/, message: '手机号格式不正确', trigger: 'blur' }
  ],
  idCard: [
    { required: true, message: '请输入身份证号', trigger: 'blur' },
    { pattern: /^\d{17}[\dXx]$/, message: '身份证号为 18 位', trigger: 'blur' }
  ],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 20, message: '密码长度 6~20 位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value !== resetForm.newPassword) {
          callback(new Error('两次输入的密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

function fillDemo(account) {
  form.username = account.username
  form.password = account.password
  formRef.value?.clearValidate()
}

async function submit() {
  if (loading.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  loading.value = true
  try {
    await store.login({ username: form.username, password: form.password })
    ElMessage.success('登录成功')
    const home = store.user?.roleCode === 'patient' ? '/patient/home' : '/dashboard'
    router.replace(route.query.redirect || home)
  } finally {
    loading.value = false
  }
}

function openReset() {
  Object.assign(resetForm, {
    realName: '',
    phone: '',
    idCard: '',
    newPassword: '',
    confirmPassword: ''
  })
  resetVisible.value = true
}

async function submitReset() {
  const valid = await resetRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  resetting.value = true
  try {
    await resetPatientPassword({
      realName: resetForm.realName,
      phone: resetForm.phone,
      idCard: resetForm.idCard,
      newPassword: resetForm.newPassword
    })
    ElMessage.success('密码已重置，请使用新密码登录')
    resetVisible.value = false
    form.username = resetForm.phone
    form.password = ''
  } finally {
    resetting.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <main class="login-shell">
      <section class="login-panel">
        <header class="login-brand">
          <img :src="clinicEmblem" alt="" />
          <span>
            <strong>社区医院门诊</strong>
            <small>诊疗与药房管理系统</small>
          </span>
        </header>

        <div class="login-heading">
          <h1>登录门诊服务</h1>
          <p>患者与医务人员从同一入口进入，系统会根据账号身份打开对应页面。</p>
        </div>

        <el-form
          ref="formRef"
          class="login-form"
          :model="form"
          :rules="rules"
          label-position="top"
          @keyup.enter="submit"
        >
          <el-form-item label="用户名" prop="username">
            <el-input
              v-model="form.username"
              size="large"
              autocomplete="username"
              placeholder="请输入用户名"
            />
          </el-form-item>
          <el-form-item label="密码" prop="password">
            <el-input
              v-model="form.password"
              size="large"
              type="password"
              autocomplete="current-password"
              placeholder="请输入密码"
              show-password
            />
          </el-form-item>
          <el-button
            class="login-submit"
            type="primary"
            size="large"
            :loading="loading"
            @click="submit"
          >
            登录系统
          </el-button>
        </el-form>

        <div class="register-row">
          <span>首次使用患者服务？</span>
          <div class="register-links">
            <router-link to="/register">创建患者账号</router-link>
            <button type="button" @click="openReset">患者忘记密码</button>
          </div>
        </div>

        <details v-if="demoMode" class="demo-drawer">
          <summary>演示账号与快捷选择</summary>
          <div class="demo-choices">
            <button
              v-for="account in demoAccounts"
              :key="account.username"
              type="button"
              @click="fillDemo(account)"
            >
              <span>{{ account.label }}</span>
              <small>{{ account.meta }}</small>
            </button>
          </div>
          <p>
            医护：admin / doctor / pharmacist / cashier，密码均为 123456<br />
            患者：13900000001 / 123456
          </p>
        </details>
      </section>

      <aside class="login-visual">
        <img :src="loginVisual" alt="社区门诊在线医疗服务插画" width="1600" height="1066" loading="eager" decoding="async" />
        <div class="visual-overlay">
          <div class="visual-top">
            <span>社区卫生服务</span>
            <i>患者 · 医护 · 药房 · 收费</i>
          </div>

          <div class="visual-copy">
            <h2>让每一次就诊，<br />都有清楚的下一步。</h2>
            <p>从预约挂号到缴费取药，关键进度集中呈现，需要时再回来查看。</p>
          </div>

          <div class="visual-services">
            <div>
              <span>01</span>
              <strong>在线预约</strong>
              <small>科室、医生与号源</small>
            </div>
            <div>
              <span>02</span>
              <strong>处方可查</strong>
              <small>药品、用法与状态</small>
            </div>
            <div>
              <span>03</span>
              <strong>缴费取药</strong>
              <small>支付、取药与退费</small>
            </div>
          </div>

          <div class="visual-foot">
            <span class="status-dot" />
            <span>全流程门诊服务入口</span>
          </div>
        </div>
      </aside>
    </main>

    <el-dialog
      v-model="resetVisible"
      title="患者找回密码"
      width="min(480px, calc(100vw - 28px))"
    >
      <el-alert
        type="info"
        :closable="false"
        title="通过原门诊档案的姓名、手机号和身份证核验身份；核验通过后直接设置新密码。"
        style="margin-bottom: 14px"
      />
      <el-form
        ref="resetRef"
        :model="resetForm"
        :rules="resetRules"
        label-width="90px"
      >
        <el-form-item label="建档姓名" prop="realName">
          <el-input v-model="resetForm.realName" maxlength="64" />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="resetForm.phone" maxlength="11" />
        </el-form-item>
        <el-form-item label="身份证号" prop="idCard">
          <el-input v-model="resetForm.idCard" maxlength="18" />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input v-model="resetForm.newPassword" type="password" show-password />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input v-model="resetForm.confirmPassword" type="password" show-password />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="resetVisible = false">取消</el-button>
        <el-button type="primary" :loading="resetting" @click="submitReset">重置密码</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.login-page {
  position: relative;
  display: grid;
  min-height: 100vh;
  place-items: center;
  padding: 30px;
  overflow: auto;
  color: var(--patient-ink);
  background: #eef4ff;
}

.page-orbit {
  position: fixed;
  pointer-events: none;
  border: 1px solid rgba(22, 119, 255, 0.1);
  border-radius: 50%;
}

.orbit-one {
  top: -190px;
  left: -120px;
  width: 470px;
  height: 470px;
}

.orbit-two {
  right: -100px;
  bottom: -170px;
  width: 400px;
  height: 400px;
  border-color: rgba(22, 119, 255, 0.13);
}

.login-shell {
  position: relative;
  z-index: 1;
  display: grid;
  grid-template-columns: minmax(0, 1.02fr) minmax(420px, 0.98fr);
  width: min(1180px, 100%);
  min-height: 710px;
  overflow: hidden;
  background: var(--patient-paper);
  border: 1px solid rgba(11, 61, 145, 0.12);
  border-radius: 28px;
  box-shadow: 0 30px 90px rgba(11, 61, 145, 0.14);
}

.login-panel {
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 50px clamp(36px, 5vw, 68px);
}

.login-brand {
  display: flex;
  align-items: center;
  gap: 11px;
}

.login-brand img {
  width: 42px;
  height: 42px;
}

.login-brand span {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
}

.login-brand strong {
  font-family: var(--patient-font-display);
  font-size: 16px;
}

.login-brand small {
  margin-top: 4px;
  color: var(--patient-muted);
  font-size: 11px;
}

.login-heading {
  margin-top: 42px;
}

.login-heading h1 {
  margin: 0;
  color: var(--patient-ink);
  font-family: var(--patient-font-display);
  font-size: clamp(36px, 4vw, 52px);
  font-weight: 650;
  letter-spacing: -0.035em;
  line-height: 1.1;
}

.login-heading p {
  max-width: 500px;
  margin: 14px 0 0;
  color: var(--patient-muted);
  font-size: 13px;
  line-height: 1.75;
}

.demo-switch {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
  margin-top: 25px;
}

.demo-switch button {
  display: flex;
  min-height: 58px;
  flex-direction: column;
  align-items: flex-start;
  justify-content: center;
  padding: 9px 13px;
  color: inherit;
  text-align: left;
  background: #f5f8fc;
  border: 1px solid #dde4dc;
  border-radius: 12px;
  cursor: pointer;
  font: inherit;
  transition: border-color 0.18s ease, background-color 0.18s ease, transform 0.18s ease;
}

.demo-switch button:hover {
  background: var(--patient-teal-wash);
  border-color: #9ebdb6;
  transform: translateY(-1px);
}

.demo-switch span {
  color: var(--patient-ink);
  font-size: 12px;
  font-weight: 700;
}

.demo-switch small {
  margin-top: 3px;
  color: var(--patient-muted);
  font-size: 11px;
}

.login-form {
  margin-top: 20px;
}

.login-form :deep(.el-form-item) {
  margin-bottom: 16px;
}

.login-form :deep(.el-form-item__label) {
  height: auto;
  margin-bottom: 7px;
  color: var(--patient-muted-strong);
  font-size: 12px;
  font-weight: 650;
  line-height: 1.2;
}

.login-form :deep(.el-input__wrapper) {
  min-height: 48px;
  padding-inline: 14px;
  background: #f8fbff;
  border-radius: 11px;
  box-shadow: 0 0 0 1px var(--patient-line) inset;
}

.login-form :deep(.el-input__wrapper.is-focus) {
  box-shadow: 0 0 0 2px rgba(22, 119, 255, 0.28) inset;
}

.login-submit {
  width: 100%;
  min-height: 50px;
  margin-top: 3px;
  border-radius: 11px;
  font-size: 14px;
  font-weight: 700;
}

.register-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 7px 10px;
  margin-top: 17px;
  color: var(--patient-muted);
  font-size: 12px;
}

.register-row a,
.register-row button {
  min-height: 44px;
  padding: 0;
  color: var(--patient-teal);
  background: transparent;
  border: 0;
  cursor: pointer;
  font: inherit;
  font-weight: 700;
  text-decoration: none;
}

.register-row button:hover,
.register-row a:hover {
  text-decoration: underline;
}

.account-note {
  display: grid;
  grid-template-columns: auto 1fr;
  gap: 10px;
  margin-top: 22px;
  padding-top: 17px;
  border-top: 1px solid var(--patient-line);
}

.account-note > span {
  color: var(--patient-orange-deep);
  font-size: 11px;
  font-weight: 700;
}

.account-note p {
  margin: 0;
  color: #7e918c;
  font-size: 11px;
  line-height: 1.7;
}

.login-visual {
  position: relative;
  min-height: 100%;
  overflow: hidden;
  background: var(--patient-ink);
}

.login-visual > img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: 70% center;
  transition: transform 0.9s cubic-bezier(0.22, 1, 0.36, 1);
}

.login-visual:hover > img {
  transform: scale(1.025);
}

.visual-overlay {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  padding: clamp(32px, 5vw, 54px);
  color: #fff;
  background: linear-gradient(
    180deg,
    rgba(7, 39, 91, 0.78) 0%,
    rgba(7, 39, 91, 0.62) 48%,
    rgba(7, 39, 91, 0.8) 100%
  );
}

.visual-top,
.visual-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.visual-top > span {
  font-family: var(--patient-font-display);
  font-size: 16px;
  font-weight: 700;
}

.visual-top i {
  color: #cfe3ff;
  font-size: 11px;
  font-style: normal;
}

.login-visual .visual-top {
  align-items: flex-start;
  flex-direction: column;
  gap: 4px;
}

.visual-top > span,
.visual-services strong {
  white-space: nowrap;
}

.visual-copy {
  margin: auto 0;
  padding: 40px 0 34px;
}

.visual-copy h2 {
  margin: 0;
  font-family: var(--patient-font-display);
  font-size: clamp(32px, 4vw, 48px);
  font-weight: 650;
  letter-spacing: -0.035em;
  line-height: 1.22;
}

.visual-copy p {
  max-width: 430px;
  margin: 18px 0 0;
  color: #d9eaff;
  font-size: 13px;
  line-height: 1.8;
}

.visual-services {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  margin-bottom: 25px;
  border-top: 1px solid rgba(255, 255, 255, 0.16);
  border-bottom: 1px solid rgba(255, 255, 255, 0.16);
}

.visual-services div {
  display: flex;
  min-height: 104px;
  flex-direction: column;
  justify-content: center;
  padding: 12px;
  border-left: 1px solid rgba(255, 255, 255, 0.16);
}

.visual-services div:first-child {
  padding-left: 0;
  border-left: 0;
}

.visual-services span {
  color: #9dccff;
  font-family: var(--patient-font-display);
  font-size: 10px;
}

.visual-services strong {
  margin-top: 8px;
  font-family: var(--patient-font-display);
  font-size: 15px;
}

.visual-services small {
  margin-top: 4px;
  color: #c5dcfa;
  font-size: 11px;
}

.visual-foot {
  justify-content: flex-start;
  color: #c8ddfb;
  font-size: 11px;
}

.status-dot {
  width: 7px;
  height: 7px;
  background: #80c8ff;
  border-radius: 50%;
  box-shadow: 0 0 0 5px rgba(143, 214, 195, 0.12);
}

@media (max-width: 960px) {
  .login-shell {
    grid-template-columns: 1fr;
    width: min(680px, 100%);
  }

  .login-panel {
    padding: 40px clamp(26px, 7vw, 54px);
  }

  .login-visual {
    min-height: 330px;
  }

  .visual-copy {
    padding: 28px 0 20px;
  }

  .visual-services {
    margin-bottom: 18px;
  }
}

@media (max-width: 600px) {
  .login-page {
    display: block;
    padding: 0;
    background: var(--patient-paper);
  }

  .page-orbit {
    display: none;
  }

  .login-shell {
    min-height: 100vh;
    border: 0;
    border-radius: 0;
    box-shadow: none;
  }

  .login-panel {
    justify-content: flex-start;
    padding: 26px 19px 32px;
  }

  .login-heading {
    margin-top: 34px;
  }

  .login-heading h1 {
    font-size: 38px;
  }

  .demo-switch {
    grid-template-columns: 1fr 1fr;
  }

  .login-visual {
    display: none;
  }

  .register-row {
    align-items: flex-start;
    flex-direction: column;
    gap: 2px;
  }

  .register-row > span {
    width: 100%;
  }

  .account-note {
    grid-template-columns: 1fr;
  }
}

/* P1: the form is the primary surface; the image remains supporting context. */
.login-page {
  background: var(--bg-page);
}

.login-shell {
  border-color: var(--line);
  border-radius: var(--radius-hero);
  box-shadow: var(--shadow-card);
}

.login-brand strong,
.visual-top > span,
.visual-copy h2,
.visual-services strong {
  font-family: var(--el-font-family);
}

.login-brand small,
.visual-top i,
.visual-services small,
.visual-foot {
  font-size: 12px;
}

.login-heading {
  margin-top: 32px;
}

.login-heading h1 {
  font-size: 28px;
  font-weight: 700;
}

.login-heading p {
  font-size: 14px;
  line-height: 1.6;
}

.login-form {
  margin-top: 24px;
}

.login-form :deep(.el-form-item__label) {
  font-size: 14px;
}

.login-form :deep(.el-input__wrapper),
.login-submit {
  border-radius: var(--radius-control);
}

.visual-overlay {
  background: linear-gradient(90deg, rgba(7, 39, 91, 0.9) 0%, rgba(7, 39, 91, 0.72) 38%, rgba(7, 39, 91, 0.18) 72%, rgba(7, 39, 91, 0.05) 100%);
}

.visual-copy h2 {
  font-size: clamp(25px, 3vw, 32px);
}

.login-visual {
  grid-row: 1;
  grid-column: 1;
}

.login-panel {
  grid-row: 1;
  grid-column: 2;
}

.visual-copy {
  max-width: 46%;
}

.visual-services,
.visual-top {
  max-width: 48%;
}

.visual-copy p {
  font-size: 14px;
  line-height: 1.6;
}

.visual-services div {
  min-height: 78px;
}

.visual-services span,
.visual-services small {
  color: #d5e4e1;
}

.demo-drawer {
  margin-top: 20px;
  padding-top: 14px;
  color: var(--ink-secondary);
  border-top: 1px solid var(--line);
  font-size: 13px;
}

.register-row {
  align-items: center;
}

.register-links {
  display: flex;
  align-items: center;
  gap: 12px;
}

.register-links a,
.register-links button {
  display: inline-flex;
  align-items: center;
  min-height: 36px;
  line-height: 1.4;
}

@media (max-width: 720px) {
  .register-row {
    align-items: flex-start;
    flex-direction: column;
  }

  .register-links {
    gap: 12px;
  }
}

.demo-drawer summary {
  min-height: 40px;
  cursor: pointer;
  font-weight: 650;
}

.demo-choices {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
  margin-top: 10px;
}

.demo-choices button {
  display: flex;
  min-height: 52px;
  flex-direction: column;
  align-items: flex-start;
  justify-content: center;
  padding: 8px 12px;
  color: var(--ink-primary);
  text-align: left;
  background: var(--bg-page);
  border: 1px solid var(--line);
  border-radius: var(--radius-control);
  cursor: pointer;
  font: inherit;
}

.demo-choices button:hover {
  border-color: var(--accent);
}

.demo-choices small {
  margin-top: 3px;
  color: var(--ink-secondary);
  font-size: 12px;
}

.demo-drawer p {
  margin: 12px 0 0;
  color: var(--ink-secondary);
  font-size: 13px;
  line-height: 1.7;
}

@media (max-width: 720px) {
  .login-panel {
    padding: 24px 20px 32px;
  }

  .login-heading h1 {
    font-size: 24px;
  }

  .login-shell {
    display: flex;
    flex-direction: column;
  }

  .login-visual {
    display: block;
    order: -1;
    min-height: 0;
    height: 168px;
  }

  .visual-overlay {
    padding: 18px 20px;
    background: linear-gradient(90deg, rgba(7, 39, 91, 0.9), rgba(7, 39, 91, 0.55) 68%, rgba(7, 39, 91, 0.18));
  }

  .visual-top,
  .visual-services,
  .visual-foot,
  .visual-copy p {
    display: none;
  }

  .visual-copy {
    max-width: 58%;
    margin: auto 0;
    padding: 0;
  }

  .visual-copy h2 {
    font-size: 20px;
    line-height: 1.3;
  }

  .demo-choices {
    grid-template-columns: 1fr;
  }
}

@media (prefers-reduced-motion: reduce) {
  .login-visual > img,
  .demo-switch button {
    transition: none;
  }
}
</style>
