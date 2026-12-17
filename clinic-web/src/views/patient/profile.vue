<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { patientApi } from '../../api/patient'
import PatientPageIntro from '../../components/PatientPageIntro.vue'

const router = useRouter()
const formRef = ref()
const loading = ref(false)
const saving = ref(false)
const info = ref({})
const passwordVisible = ref(false)
const changingPassword = ref(false)
const passwordRef = ref()
const bindVisible = ref(false)
const binding = ref(false)
const bindRef = ref()
const elderMode = ref(localStorage.getItem('clinic_elder_mode') === '1')

function toggleElder(value) {
  localStorage.setItem('clinic_elder_mode', value ? '1' : '0')
  window.dispatchEvent(new Event('clinic-elder-change'))
}

const form = reactive({
  phone: '',
  address: '',
  allergyHistory: ''
})

const rules = {
  phone: [{ pattern: /^1\d{10}$/, message: '手机号格式不正确', trigger: 'blur' }]
}

const passwordForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

const passwordRules = {
  oldPassword: [{ required: true, message: '请输入当前密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 20, message: '密码长度 6~20 位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value !== passwordForm.newPassword) {
          callback(new Error('两次输入的密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

const bindForm = reactive({
  realName: '',
  phone: '',
  idCard: '',
  currentPassword: ''
})

const bindRules = {
  realName: [{ required: true, message: '请输入门诊档案姓名', trigger: 'blur' }],
  phone: [
    { required: true, message: '请输入门诊档案手机号', trigger: 'blur' },
    { pattern: /^1\d{10}$/, message: '手机号格式不正确', trigger: 'blur' }
  ],
  idCard: [
    { required: true, message: '请输入身份证号', trigger: 'blur' },
    { pattern: /^\d{17}[\dXx]$/, message: '身份证号为 18 位', trigger: 'blur' }
  ],
  currentPassword: [{ required: true, message: '请输入当前登录密码', trigger: 'blur' }]
}

async function load() {
  loading.value = true
  try {
    const data = await patientApi.profile()
    info.value = data || {}
    Object.assign(form, {
      phone: data?.phone || '',
      address: data?.address || '',
      allergyHistory: data?.allergyHistory || ''
    })
  } catch {
    info.value = info.value || {}
  } finally {
    loading.value = false
  }
}

async function save() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  saving.value = true
  try {
    await patientApi.updateProfile({ ...form })
    ElMessage.success('资料已更新')
    await load()
  } finally {
    saving.value = false
  }
}

function openPassword() {
  Object.assign(passwordForm, { oldPassword: '', newPassword: '', confirmPassword: '' })
  passwordVisible.value = true
}

async function changePassword() {
  const valid = await passwordRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  changingPassword.value = true
  try {
    await patientApi.changePassword({
      oldPassword: passwordForm.oldPassword,
      newPassword: passwordForm.newPassword
    })
    ElMessage.success('密码已修改，下次登录请使用新密码')
    passwordVisible.value = false
  } finally {
    changingPassword.value = false
  }
}

function openBind() {
  Object.assign(bindForm, { realName: '', phone: '', idCard: '', currentPassword: '' })
  bindVisible.value = true
}

async function bindProfile() {
  const valid = await bindRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  binding.value = true
  try {
    await patientApi.bindExistingProfile({ ...bindForm })
    ElMessage.success('已改绑到原门诊档案')
    bindVisible.value = false
    await load()
  } finally {
    binding.value = false
  }
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="profile">
    <PatientPageIntro
      eyebrow="Account"
      title="个人中心"
      description="核对手机号、住址与过敏史，让接诊时的信息更完整。建档身份信息如有变化，需要到门诊前台办理。"
    >
      <el-button @click="router.push('/patient/appointments')">查看我的挂号</el-button>
    </PatientPageIntro>

    <el-card shadow="never" class="service-links">
      <template #header><strong>我的健康服务</strong></template>
      <div class="feature-link-grid">
        <button @click="router.push('/patient/family')"><b>就诊人管理</b><span>本人及家人档案</span></button>
        <button @click="router.push('/patient/card')"><b>电子就诊卡</b><span>出示专用二维码</span></button>
        <button @click="router.push('/patient/notifications')"><b>消息中心</b><span>查看就诊进度</span></button>
        <button @click="router.push('/patient/archive')"><b>健康档案</b><span>时间轴与健康趋势</span></button>
      </div>
      <div class="elder-switch">
        <div><b>适老模式</b><span>字号放大 1.25 倍，按钮加高，首页突出四个大入口</span></div>
        <el-switch v-model="elderMode" active-text="已开启" inactive-text="未开启" @change="toggleElder" />
      </div>
    </el-card>

    <el-card shadow="never">
      <template #header>个人资料</template>

      <el-descriptions :column="2" border>
        <el-descriptions-item label="姓名">{{ info.name }}</el-descriptions-item>
        <el-descriptions-item label="性别">{{ info.gender === 1 ? '男' : '女' }}</el-descriptions-item>
        <el-descriptions-item label="身份证号">{{ info.idCard || '未填写' }}</el-descriptions-item>
        <el-descriptions-item label="登录账号">{{ info.username }}</el-descriptions-item>
      </el-descriptions>

      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px" style="margin-top: 20px">
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="form.phone" maxlength="11" />
        </el-form-item>
        <el-form-item label="住址">
          <el-input v-model="form.address" maxlength="200" />
        </el-form-item>
        <el-form-item label="过敏史">
          <el-input
            v-model="form.allergyHistory"
            type="textarea"
            :rows="2"
            maxlength="255"
            show-word-limit
            placeholder="如 青霉素过敏，没有可留空"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="saving" @click="save">保存修改</el-button>
          <el-button @click="load">重置</el-button>
        </el-form-item>
      </el-form>

      <el-alert
        type="info"
        :closable="false"
        title="姓名、性别与身份证属于建档信息，如需修改请携带证件到门诊前台办理。"
      />
      <div class="account-actions">
        <el-button @click="openPassword">修改登录密码</el-button>
        <el-button @click="openBind">关联已有门诊档案</el-button>
      </div>
    </el-card>

    <el-dialog v-model="passwordVisible" title="修改登录密码" width="440px">
      <el-form
        ref="passwordRef"
        :model="passwordForm"
        :rules="passwordRules"
        label-width="90px"
      >
        <el-form-item label="当前密码" prop="oldPassword">
          <el-input v-model="passwordForm.oldPassword" type="password" show-password />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input v-model="passwordForm.newPassword" type="password" show-password />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input v-model="passwordForm.confirmPassword" type="password" show-password />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="passwordVisible = false">取消</el-button>
        <el-button type="primary" :loading="changingPassword" @click="changePassword">
          确认修改
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="bindVisible" title="关联已有门诊档案" width="500px">
      <el-alert
        type="warning"
        :closable="false"
        title="仅当前档案没有挂号、处方或收费记录时可改绑；改绑后，本账号将显示原门诊档案的历史记录。"
        style="margin-bottom: 14px"
      />
      <el-form ref="bindRef" :model="bindForm" :rules="bindRules" label-width="100px">
        <el-form-item label="档案姓名" prop="realName">
          <el-input v-model="bindForm.realName" maxlength="64" />
        </el-form-item>
        <el-form-item label="档案手机号" prop="phone">
          <el-input v-model="bindForm.phone" maxlength="11" />
        </el-form-item>
        <el-form-item label="身份证号" prop="idCard">
          <el-input v-model="bindForm.idCard" maxlength="18" />
        </el-form-item>
        <el-form-item label="当前密码" prop="currentPassword">
          <el-input v-model="bindForm.currentPassword" type="password" show-password />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="bindVisible = false">取消</el-button>
        <el-button type="primary" :loading="binding" @click="bindProfile">核验并关联</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.profile {
  max-width: 1040px;
}

.account-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 16px;
}

.service-links { margin-bottom: 18px; }
.feature-link-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 10px; }
.feature-link-grid button { display: flex; align-items: flex-start; flex-direction: column; gap: 5px; padding: 15px; color: inherit; text-align: left; cursor: pointer; background: #f3f8f6; border: 1px solid #d7e4e1; border-radius: 11px; }
.feature-link-grid span, .elder-switch span { color: var(--ink-secondary); font-size: 12px; }
.elder-switch { display: flex; align-items: center; justify-content: space-between; gap: 20px; padding-top: 18px; margin-top: 18px; border-top: 1px solid #e4ebe9; }
.elder-switch div { display: flex; flex-direction: column; gap: 4px; }
@media(max-width:760px){.feature-link-grid{grid-template-columns:repeat(2,1fr)}.elder-switch{align-items:flex-start;flex-direction:column}}

.profile :deep(.el-card__header) {
  color: var(--patient-ink);
  font-family: var(--patient-font-display);
  font-size: 20px;
  font-weight: 650;
}

.profile :deep(.el-descriptions) {
  overflow: hidden;
  border-radius: 12px;
}

.profile :deep(.el-form) {
  max-width: 760px;
  margin-top: 22px;
}

@media (max-width: 680px) {
  .profile :deep(.el-descriptions__body) {
    overflow-x: auto;
  }

  .profile :deep(.el-form-item) {
    align-items: flex-start;
    flex-direction: column;
  }

  .profile :deep(.el-form-item__label) {
    justify-content: flex-start;
    width: auto !important;
    height: auto;
    margin-bottom: 7px;
  }

  .profile :deep(.el-form-item__content) {
    width: 100%;
    margin-left: 0 !important;
  }

  .account-actions :deep(.el-button) {
    width: 100%;
    margin-left: 0;
  }
}
</style>
