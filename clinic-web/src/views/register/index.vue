<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '../../store/user'

const router = useRouter()
const store = useUserStore()
const formRef = ref()
const loading = ref(false)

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
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1\d{10}$/, message: '手机号格式不正确', trigger: 'blur' }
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
    router.replace('/patient/home')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="register-page">
    <div class="brand">
      <h1>患者注册</h1>
      <p>注册后可在手机上完成挂号、查看处方与在线缴费</p>
      <ul>
        <li>手机号作为登录账号</li>
        <li>身份证用于建立门诊档案，可与现场建档信息对应</li>
        <li>已有档案且尚未绑定账号时，姓名、手机号、身份证一致即可自动关联</li>
      </ul>
    </div>

    <el-card class="register-card">
      <h2>创建患者账号</h2>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-form-item label="姓名" prop="realName">
          <el-input v-model="form.realName" placeholder="请输入真实姓名" />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="form.phone" maxlength="11" placeholder="将作为登录账号" />
        </el-form-item>
        <el-form-item label="性别">
          <el-radio-group v-model="form.gender">
            <el-radio :value="1">男</el-radio>
            <el-radio :value="2">女</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="身份证号（选填）" prop="idCard">
          <el-input v-model="form.idCard" maxlength="18" placeholder="已建档患者请填写原身份证" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="form.password" type="password" show-password placeholder="6~20 位" />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirm">
          <el-input v-model="form.confirm" type="password" show-password placeholder="再次输入密码" />
        </el-form-item>
        <el-button type="primary" :loading="loading" style="width: 100%" @click="submit">
          注册并登录
        </el-button>
      </el-form>
      <div class="login-row">
        <span>已有账号？</span>
        <router-link to="/login">返回登录</router-link>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.register-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 80px;
  background: #f0f4f8;
  padding: 24px;
}

.brand h1 {
  font-size: 26px;
  margin: 0 0 12px;
}

.brand p {
  margin: 6px 0;
  color: #606266;
  font-size: 14px;
}

.brand ul {
  margin: 16px 0 0;
  padding-left: 18px;
  color: #909399;
  font-size: 13px;
  line-height: 1.9;
}

.register-card {
  width: 380px;
}

.register-card h2 {
  font-size: 17px;
  margin: 0 0 16px;
}

.login-row {
  display: flex;
  justify-content: center;
  gap: 6px;
  margin-top: 12px;
  font-size: 13px;
  color: #909399;
}

.login-row a {
  color: #409eff;
  text-decoration: none;
}
</style>
