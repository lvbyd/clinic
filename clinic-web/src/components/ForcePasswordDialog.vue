<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { changeOwnPassword } from '../api/auth'
import { useUserStore } from '../store/user'

const store = useUserStore()
const router = useRouter()
const formRef = ref()
const saving = ref(false)
const form = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

const visible = computed(() => !!store.token && !!store.user?.mustChangePassword)

const rules = {
  oldPassword: [{ required: true, message: '请输入当前密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 8, max: 20, message: '新密码需 8~20 位', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (!/[A-Za-z]/.test(value) || !/\d/.test(value)) {
          callback(new Error('新密码需同时包含字母和数字'))
        } else if (value === form.oldPassword) {
          callback(new Error('新密码不能与当前密码相同'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== form.newPassword) {
          callback(new Error('两次输入的密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

function resetForm() {
  form.oldPassword = ''
  form.newPassword = ''
  form.confirmPassword = ''
  formRef.value?.clearValidate()
}

watch(visible, (value) => {
  if (value) {
    resetForm()
  }
})

async function submit() {
  if (saving.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    await changeOwnPassword({
      oldPassword: form.oldPassword,
      newPassword: form.newPassword
    })
    await store.fetchMe()
    ElMessage.success('密码已更新，请使用新密码继续使用系统')
    resetForm()
  } finally {
    saving.value = false
  }
}

function logout() {
  store.reset()
  router.replace('/login')
}
</script>

<template>
  <el-dialog
    :model-value="visible"
    title="首次登录请修改初始密码"
    width="460px"
    :close-on-click-modal="false"
    :close-on-press-escape="false"
    :show-close="false"
  >
    <el-alert
      type="warning"
      :closable="false"
      show-icon
      title="该账号由管理员创建，初始密码只能使用一次"
      description="修改密码前无法使用其他功能；本次修改会记入操作审计。"
      style="margin-bottom: 12px"
    />
    <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
      <el-form-item label="当前密码" prop="oldPassword">
        <el-input v-model="form.oldPassword" type="password" show-password placeholder="请输入初始密码" />
      </el-form-item>
      <el-form-item label="新密码" prop="newPassword">
        <el-input v-model="form.newPassword" type="password" show-password placeholder="至少 8 位，含字母和数字" />
      </el-form-item>
      <el-form-item label="确认密码" prop="confirmPassword">
        <el-input
          v-model="form.confirmPassword"
          type="password"
          show-password
          placeholder="请再次输入新密码"
          @keyup.enter="submit"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="logout">退出登录</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存并继续</el-button>
    </template>
  </el-dialog>
</template>
