<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '../../store/user'

const store = useUserStore()
const route = useRoute()
const router = useRouter()
const formRef = ref()
const loading = ref(false)

const form = reactive({
  username: 'admin',
  password: '123456'
})

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

async function submit() {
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
</script>

<template>
  <div class="login-page">
    <div class="brand">
      <h1>社区医院门诊诊疗与药房管理系统</h1>
      <p>挂号 · 接诊 · 开方 · 缴费 · 发药 全流程管理</p>
      <p class="tip">内置 AI 导诊、处方辅助审核与智能问答</p>
    </div>

    <el-card class="login-card">
      <h2>账号登录</h2>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @keyup.enter="submit">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" placeholder="请输入用户名" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="form.password" type="password" placeholder="请输入密码" show-password />
        </el-form-item>
        <el-button type="primary" :loading="loading" style="width: 100%" @click="submit">
          登录
        </el-button>
      </el-form>
      <div class="register-row">
        <span>还没有账号？</span>
        <router-link to="/register">患者注册</router-link>
      </div>
      <p class="accounts">
        测试账号：admin / doctor / pharmacist / cashier，密码均为 123456<br />
        患者账号：13900000001 / 123456（陈国强）
      </p>
    </el-card>
  </div>
</template>

<style scoped>
.login-page {
  height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 80px;
  background: #f0f4f8;
}

.brand h1 {
  font-size: 24px;
  margin: 0 0 12px;
  color: #303133;
}

.brand p {
  margin: 6px 0;
  color: #606266;
  font-size: 14px;
}

.brand .tip {
  color: #409eff;
}

.login-card {
  width: 340px;
}

.login-card h2 {
  font-size: 17px;
  margin: 0 0 16px;
}

.accounts {
  margin: 14px 0 0;
  font-size: 12px;
  color: #909399;
  line-height: 1.6;
}

.register-row {
  display: flex;
  justify-content: center;
  gap: 6px;
  margin-top: 12px;
  font-size: 13px;
  color: #909399;
}

.register-row a {
  color: #409eff;
  text-decoration: none;
}
</style>
