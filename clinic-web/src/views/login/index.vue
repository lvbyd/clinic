<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '../../store/user'
import { resetPatientPassword } from '../../api/auth'
import AuthShell from '../../components/AuthShell.vue'
import { authSwitchLocation, safeRedirect } from '../../utils/authRedirect'
import { LOGIN_EXPIRED_MESSAGE } from '../../utils/authSession'

const store = useUserStore()
const route = useRoute()
const router = useRouter()
const formRef = ref()
const loading = ref(false)
const resetVisible = ref(false)
const resetting = ref(false)
const resetRef = ref()
const demoMode = import.meta.env.VITE_DEMO_MODE === 'true'
const registerLink = computed(() => authSwitchLocation('/register', route.query.redirect))

onMounted(() => {
  if (route.query.reason !== 'expired') return
  ElMessage.error(LOGIN_EXPIRED_MESSAGE)
  const query = { ...route.query }
  delete query.reason
  router.replace({ path: '/login', query })
})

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
    { required: true, message: '请输入登录手机号', trigger: 'blur' },
    { pattern: /^1\d{10}$/, message: '登录手机号格式不正确', trigger: 'blur' }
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
    router.replace(safeRedirect(route.query.redirect) || store.homePath)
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
  <AuthShell
    title="登录门诊服务"
    description="患者与医务人员从同一入口进入，系统会根据账号身份打开对应页面。"
  >
    <el-form
      ref="formRef"
      class="auth-form"
      :model="form"
      :rules="rules"
      label-position="top"
      @keyup.enter="submit"
    >
      <el-form-item label="账号或医生姓名" prop="username">
        <el-input
          v-model="form.username"
          size="large"
          autocomplete="username"
          placeholder="请输入编号账号、医生姓名或登录手机号"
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
        class="auth-submit"
        type="primary"
        size="large"
        :loading="loading"
        @click="submit"
      >
        登录系统
      </el-button>
    </el-form>

    <template #footer>
      <div class="auth-switch">
        <span>没有账号？</span>
        <router-link :to="registerLink">去注册</router-link>
        <span class="separator">·</span>
        <button type="button" @click="openReset">患者忘记密码</button>
      </div>
    </template>

    <template v-if="demoMode" #demo>
      <details class="auth-demo">
        <summary>演示账号与快捷选择</summary>
        <div class="auth-demo-choices">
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
          医生：doctor1–doctor41；管理：admin；其他岗位：pharmacist / cashier，密码均为 123456<br />
          患者：13900000001 / 123456
        </p>
      </details>
    </template>
  </AuthShell>

  <el-dialog
    v-model="resetVisible"
    title="患者找回密码"
    width="min(480px, calc(100vw - 28px))"
  >
    <el-alert
      type="info"
      :closable="false"
      title="通过原门诊档案的姓名、就诊人联系电话和身份证核验身份；核验通过后直接设置新密码。"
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
      <el-form-item label="就诊人联系电话" prop="phone">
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
</template>
