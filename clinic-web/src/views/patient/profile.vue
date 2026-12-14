<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { patientApi } from '../../api/patient'

const formRef = ref()
const loading = ref(false)
const saving = ref(false)
const info = ref({})

const form = reactive({
  phone: '',
  address: '',
  allergyHistory: ''
})

const rules = {
  phone: [{ pattern: /^1\d{10}$/, message: '手机号格式不正确', trigger: 'blur' }]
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

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="profile">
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
    </el-card>
  </div>
</template>

<style scoped>
.profile {
  max-width: 900px;
}
</style>
