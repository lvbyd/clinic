<script setup>
import { computed, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '../../store/user'
import AuthShell from '../../components/AuthShell.vue'
import { authSwitchLocation, safeRedirect } from '../../utils/authRedirect'

const route = useRoute()
const router = useRouter()
const store = useUserStore()
const formRef = ref()
const loading = ref(false)
const loginLink = computed(() => authSwitchLocation('/login', route.query.redirect))

const form = reactive({
  realName: '',
  phone: '',
  gender: 1,
  idCard: '',
  password: '',
  confirm: ''
})

const rules = {
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  phone: [
    { required: true, message: '请输入登录手机号', trigger: 'blur' },
    { pattern: /^1\d{10}$/, message: '登录手机号格式不正确', trigger: 'blur' }
  ],
  idCard: [{ pattern: /^\d{17}[\dXx]$/, message: '身份证号为 18 位', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 20, message: '密码长度 6~20 位', trigger: 'blur' }
  ],
  confirm: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value !== form.password) {
          callback(new Error('两次输入的密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

async function submit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  loading.value = true
  try {
    await store.register({
      realName: form.realName,
      phone: form.phone,
      gender: form.gender,
      idCard: form.idCard || null,
      password: form.password
    })
    ElMessage.success('注册成功，已自动登录')
    router.replace(safeRedirect(route.query.redirect) || '/patient/home')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <AuthShell
    title="创建患者账号"
    description="注册后可在手机上完成挂号、查看处方与在线缴费；登录手机号将作为账号。"
  >
    <el-form
      ref="formRef"
      class="auth-form"
      :model="form"
      :rules="rules"
      label-position="top"
      @keyup.enter="submit"
    >
      <el-form-item label="姓名" prop="realName">
        <el-input v-model="form.realName" size="large" placeholder="请输入真实姓名" autocomplete="name" />
      </el-form-item>
      <el-form-item label="登录手机号" prop="phone">
        <el-input
          v-model="form.phone"
          size="large"
          maxlength="11"
          placeholder="将作为登录账号"
          autocomplete="tel"
        />
      </el-form-item>
      <el-form-item label="性别">
        <el-radio-group v-model="form.gender">
          <el-radio :value="1">男</el-radio>
          <el-radio :value="2">女</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="身份证号（选填）" prop="idCard">
        <el-input
          v-model="form.idCard"
          size="large"
          maxlength="18"
          placeholder="已建档患者请填写原身份证"
          autocomplete="off"
        />
      </el-form-item>
      <el-form-item label="密码" prop="password">
        <el-input
          v-model="form.password"
          size="large"
          type="password"
          show-password
          placeholder="6~20 位"
          autocomplete="new-password"
        />
      </el-form-item>
      <el-form-item label="确认密码" prop="confirm">
        <el-input
          v-model="form.confirm"
          size="large"
          type="password"
          show-password
          placeholder="再次输入密码"
          autocomplete="new-password"
        />
      </el-form-item>
      <el-button
        class="auth-submit"
        type="primary"
        size="large"
        :loading="loading"
        @click="submit"
      >
        注册并登录
      </el-button>
    </el-form>

    <template #footer>
      <div class="auth-switch">
        <span>已有账号？</span>
        <router-link :to="loginLink">去登录</router-link>
      </div>
    </template>
  </AuthShell>
</template>
