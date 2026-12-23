<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { experienceApi } from '../../api/experience'
import { usePatientStore } from '../../store/patient'

const patientStore = usePatientStore()
const open = ref(false)
const submitting = ref(false)
const loading = ref(true)
const loadError = ref('')
const formRef = ref()
const identityOpen = ref(false)
const identityPatient = ref(null)
const identityValue = ref('')
const identitySaving = ref(false)
const form = reactive({
  name: '', gender: 1, birthday: '', idCard: '', phone: '', relation: '父亲'
})
const rules = {
  name: [{ required: true, message: '请填写姓名', trigger: 'blur' }],
  birthday: [{ required: true, message: '请选择生日', trigger: 'change' }],
  idCard: [
    { required: true, message: '请填写身份证号', trigger: 'blur' },
    { pattern: /^\d{17}[\dXx]$/, message: '请输入 18 位身份证号', trigger: 'blur' }
  ],
  phone: [
    { required: true, message: '请填写就诊人联系电话', trigger: 'blur' },
    { pattern: /^1\d{10}$/, message: '请输入 11 位就诊人联系电话', trigger: 'blur' }
  ]
}
const full = computed(() => patientStore.family.length >= 5)
const maskIdCard = (value) => {
  const idCard = String(value || '')
  return idCard.length >= 10 ? idCard.replace(/^(.{6}).*(.{4})$/, '$1********$2') : (idCard || '未登记')
}

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    await patientStore.load()
  } catch {
    loadError.value = '暂无法读取就诊人，请检查网络后重试'
  } finally {
    loading.value = false
  }
}

function selectPatient(item) {
  patientStore.select(item.patientId)
  window.location.reload()
}

function openForm() {
  Object.assign(form, { name: '', gender: 1, birthday: '', idCard: '', phone: '', relation: '父亲' })
  open.value = true
}

function openIdentity(item) {
  identityPatient.value = item
  identityValue.value = ''
  identityOpen.value = true
}

async function saveIdentity() {
  if (!/^\d{17}[\dXx]$/.test(identityValue.value.trim())) {
    ElMessage.warning('请输入 18 位身份证号')
    return
  }
  identitySaving.value = true
  try {
    await experienceApi.supplementIdentity(identityPatient.value.patientId, identityValue.value.trim())
    identityOpen.value = false
    await patientStore.load()
    ElMessage.success('身份证信息已补录')
  } finally {
    identitySaving.value = false
  }
}

async function submit() {
  await formRef.value.validate()
  submitting.value = true
  try {
    const id = await experienceApi.addFamily(form)
    ElMessage.success('就诊人已添加')
    open.value = false
    await patientStore.load()
    const added = patientStore.family.find(item => Number(item.patientId) === Number(id))
    if (added) selectPatient(added)
  } finally {
    submitting.value = false
  }
}

async function makeDefault(item) {
  await experienceApi.defaultFamily(item.id)
  await patientStore.load()
  selectPatient(item)
}

async function remove(item) {
  await ElMessageBox.confirm(
    `解绑后将无法从当前账号查看 ${item.name} 的数据，历史就诊记录仍会保留。`,
    '确认解绑',
    { confirmButtonText: '确认解绑', cancelButtonText: '取消', type: 'warning' }
  )
  await experienceApi.removeFamily(item.id)
  if (patientStore.selectedPatientId === item.patientId) {
    patientStore.select(null)
  }
  await patientStore.load()
  ElMessage.success('已解绑，历史档案未删除')
}

onMounted(load)
</script>

<template>
  <section class="patient-feature family-page">
    <header class="feature-head">
      <div>
        <h1>就诊人管理</h1>
        <p>为本人和家人分别挂号、缴费与查看报告。切换就诊人后，全站只显示该成员的数据。</p>
      </div>
      <el-button type="primary" :disabled="full" @click="openForm">
        {{ full ? '已绑定 5 位就诊人' : '添加就诊人' }}
      </el-button>
    </header>
    <el-alert
      v-if="full"
      title="每位账号最多绑定 5 位就诊人（含本人）。解绑一位后可继续添加。"
      type="info"
      :closable="false"
      show-icon
    />
    <el-alert
      v-if="loadError"
      :title="loadError"
      type="error"
      :closable="false"
      show-icon
      class="load-error"
    >
      <template #default><el-button type="primary" plain @click="load">重新加载</el-button></template>
    </el-alert>
    <div v-loading="loading" class="family-grid">
      <article v-for="item in patientStore.family" :key="item.id" class="person-card">
        <div class="person-top">
          <span class="person-avatar">{{ String(item.name || '未').slice(0, 1) }}</span>
          <div>
            <h2>{{ item.name }} <small>{{ item.relation }}</small></h2>
            <p>{{ item.gender === 1 ? '男' : '女' }} · {{ item.age }} 岁</p>
            <p v-if="item.loginPhone">登录手机号 {{ item.loginPhone }}</p>
            <p>就诊人联系电话 {{ item.contactPhone || item.phone || '未登记' }}</p>
          </div>
          <span v-if="item.isDefault" class="default-tag">默认</span>
        </div>
        <dl>
          <div><dt>身份证号</dt><dd>{{ maskIdCard(item.idCard) }}</dd></div>
        </dl>
        <div class="card-actions">
          <el-button type="primary" :disabled="Number(item.patientId) === patientStore.selectedPatientId" @click="selectPatient(item)">
            {{ Number(item.patientId) === patientStore.selectedPatientId ? '当前就诊人' : '切换至此就诊人' }}
          </el-button>
          <el-button v-if="!item.idCard" type="warning" plain @click="openIdentity(item)">补录身份证</el-button>
          <el-button
            v-if="!item.isDefault"
            type="primary"
            plain
            @click="makeDefault(item)"
          >设为默认</el-button>
          <el-button
            v-if="item.relation !== '本人'"
            type="danger"
            plain
            @click="remove(item)"
          >解绑</el-button>
        </div>
      </article>
    </div>

    <el-dialog v-model="open" title="添加就诊人" width="min(560px, 92vw)" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <div class="form-grid">
          <el-form-item label="姓名" prop="name">
            <el-input v-model="form.name" maxlength="30" />
          </el-form-item>
          <el-form-item label="关系">
            <el-select v-model="form.relation" style="width:100%">
              <el-option v-for="r in ['父亲','母亲','配偶','子女','其他']" :key="r" :label="r" :value="r" />
            </el-select>
          </el-form-item>
          <el-form-item label="性别">
            <el-radio-group v-model="form.gender">
              <el-radio :value="1">男</el-radio>
              <el-radio :value="2">女</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="出生日期" prop="birthday">
            <el-date-picker v-model="form.birthday" type="date" value-format="YYYY-MM-DD" style="width:100%" />
          </el-form-item>
          <el-form-item label="身份证号" prop="idCard">
            <el-input v-model="form.idCard" maxlength="18" />
          </el-form-item>
          <el-form-item label="就诊人联系电话" prop="phone">
            <el-input v-model="form.phone" maxlength="11" />
          </el-form-item>
        </div>
      </el-form>
      <template #footer>
        <el-button @click="open = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存就诊人</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="identityOpen" title="补录身份证" width="min(460px, 92vw)" destroy-on-close>
      <p>{{ identityPatient?.name }} 的出生日期为 {{ identityPatient?.birthday }}，身份证出生日期需与档案一致。</p>
      <el-input v-model="identityValue" maxlength="18" placeholder="18 位身份证号" />
      <template #footer>
        <el-button @click="identityOpen = false">取消</el-button>
        <el-button type="primary" :loading="identitySaving" @click="saveIdentity">保存</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.patient-feature { max-width: 1120px; margin: 0 auto; padding: 34px 0 64px; }
.feature-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 24px; margin-bottom: 24px; }
h1 { margin: 4px 0 8px; color: var(--patient-ink); font: 700 36px/1.15 var(--patient-title-font); }
.eyebrow { margin: 0; color: var(--patient-teal); font-size: 12px; font-weight: 800; letter-spacing: .16em; }
.feature-head p:last-child { max-width: 650px; margin: 0; color: var(--patient-muted); }
.family-grid { display: grid; grid-template-columns: repeat(2, 1fr); gap: 18px; margin-top: 20px; }
.load-error { margin-top: 16px; }
.person-card { padding: 22px; background: var(--patient-paper); border: 1px solid var(--patient-line); border-radius: 16px; }
.person-top { display: flex; align-items: center; gap: 13px; }
.person-avatar { display: grid; width: 48px; height: 48px; flex: 0 0 auto; place-items: center; color: #fff; background: var(--patient-teal); border-radius: 50%; font-weight: 800; }
.person-top h2 { margin: 0; font-size: 18px; }
.person-top h2 small { margin-left: 6px; color: var(--patient-muted); font-weight: 500; }
.person-top p { margin: 5px 0 0; color: var(--patient-muted); font-size: 13px; }
.default-tag { margin-left: auto; padding: 4px 9px; color: #9a5d12; background: #fff1d8; border-radius: 99px; font-size: 12px; }
dl { margin: 20px 0; }
dl div { display: flex; justify-content: space-between; padding: 10px 0; border-top: 1px dashed var(--patient-line); }
dt { color: var(--patient-muted); }
dd { margin: 0; font-variant-numeric: tabular-nums; }
.card-actions { display: flex; gap: 8px; }
.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 16px; }
@media (max-width: 720px) {
  .feature-head { align-items: stretch; flex-direction: column; }
  .family-grid, .form-grid { grid-template-columns: 1fr; }
  h1 { font-size: 30px; }
}
</style>
