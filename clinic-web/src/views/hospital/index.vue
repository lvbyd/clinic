<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import TablePage from '../../components/TablePage.vue'
import { hospitalApi } from '../../api/hospital'

const activeTab = ref('profile')
const infoLoading = ref(false)
const infoSaving = ref(false)
const infoRef = ref()
const announcementRef = ref()

const infoForm = reactive({
  hospitalName: '',
  subtitle: '',
  levelName: '',
  address: '',
  phone: '',
  emergencyPhone: '',
  serviceHours: '',
  registrationHours: '',
  introduction: '',
  features: '',
  transport: ''
})

const infoRules = {
  hospitalName: [{ required: true, message: '请输入医院名称', trigger: 'blur' }]
}

const dialogVisible = ref(false)
const formRef = ref()
const saving = ref(false)
const editingId = ref(null)
const announcementForm = reactive({
  title: '',
  category: '医院公告',
  summary: '',
  content: '',
  isTop: 0,
  publishStatus: 2,
  expireTime: null
})

const announcementRules = {
  title: [{ required: true, message: '请输入公告标题', trigger: 'blur' }],
  category: [{ required: true, message: '请输入公告分类', trigger: 'blur' }],
  content: [{ required: true, message: '请输入公告正文', trigger: 'blur' }]
}

function fetchAnnouncements(params) {
  return hospitalApi.announcements({
    page: params.page,
    size: params.size,
    keyword: params.keyword,
    publishStatus: params.status
  })
}

async function loadInfo() {
  infoLoading.value = true
  try {
    const data = await hospitalApi.info()
    Object.assign(infoForm, data || {})
  } finally {
    infoLoading.value = false
  }
}

async function saveInfo() {
  const valid = await infoRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  infoSaving.value = true
  try {
    await hospitalApi.updateInfo({ ...infoForm })
    ElMessage.success('医院资料已更新')
  } finally {
    infoSaving.value = false
  }
}

function resetAnnouncementForm() {
  editingId.value = null
  Object.assign(announcementForm, {
    title: '',
    category: '医院公告',
    summary: '',
    content: '',
    isTop: 0,
    publishStatus: 2,
    expireTime: null
  })
}

function openCreate() {
  resetAnnouncementForm()
  dialogVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  Object.assign(announcementForm, {
    title: row.title,
    category: row.category,
    summary: row.summary || '',
    content: row.content,
    isTop: row.isTop,
    publishStatus: row.publishStatus,
    expireTime: row.expireTime || null
  })
  dialogVisible.value = true
}

async function saveAnnouncement() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  saving.value = true
  try {
    const payload = {
      ...announcementForm,
      summary: announcementForm.summary || null,
      expireTime: announcementForm.expireTime || null
    }
    if (editingId.value) {
      await hospitalApi.updateAnnouncement(editingId.value, payload)
      ElMessage.success('公告已更新')
    } else {
      await hospitalApi.createAnnouncement(payload)
      ElMessage.success(announcementForm.publishStatus === 2 ? '公告已发布' : '草稿已保存')
    }
    dialogVisible.value = false
    announcementRef.value?.load()
  } finally {
    saving.value = false
  }
}

function rowPayload(row, publishStatus = row.publishStatus) {
  return {
    title: row.title,
    category: row.category,
    summary: row.summary || null,
    content: row.content,
    isTop: row.isTop,
    publishStatus,
    expireTime: row.expireTime || null
  }
}

async function togglePublish(row) {
  const next = row.publishStatus === 2 ? 1 : 2
  await hospitalApi.updateAnnouncement(row.id, rowPayload(row, next))
  ElMessage.success(next === 2 ? '公告已发布' : '公告已下线为草稿')
  announcementRef.value?.load()
}

async function toggleTop(row) {
  const payload = rowPayload(row)
  payload.isTop = row.isTop === 1 ? 0 : 1
  await hospitalApi.updateAnnouncement(row.id, payload)
  ElMessage.success(payload.isTop === 1 ? '公告已置顶' : '已取消置顶')
  announcementRef.value?.load()
}

async function removeAnnouncement(row) {
  const confirmed = await ElMessageBox.confirm(
    `确认删除公告“${row.title}”？删除后患者端不再展示。`,
    '删除公告',
    { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' }
  ).catch(() => false)
  if (!confirmed) {
    return
  }
  await hospitalApi.deleteAnnouncement(row.id)
  ElMessage.success('公告已删除')
  announcementRef.value?.load()
}

onMounted(loadInfo)
</script>

<template>
  <el-tabs v-model="activeTab">
    <el-tab-pane label="医院简介设置" name="profile">
      <el-card v-if="activeTab === 'profile'" v-loading="infoLoading" shadow="never">
        <el-form ref="infoRef" :model="infoForm" :rules="infoRules" label-width="110px">
          <div class="form-grid">
            <el-form-item label="医院名称" prop="hospitalName">
              <el-input v-model="infoForm.hospitalName" maxlength="128" />
            </el-form-item>
            <el-form-item label="宣传副标题">
              <el-input v-model="infoForm.subtitle" maxlength="128" />
            </el-form-item>
            <el-form-item label="机构类型">
              <el-input v-model="infoForm.levelName" maxlength="64" />
            </el-form-item>
            <el-form-item label="咨询电话">
              <el-input v-model="infoForm.phone" maxlength="32" />
            </el-form-item>
            <el-form-item label="值班电话">
              <el-input v-model="infoForm.emergencyPhone" maxlength="32" />
            </el-form-item>
            <el-form-item label="医院地址">
              <el-input v-model="infoForm.address" maxlength="255" />
            </el-form-item>
            <el-form-item label="门诊时间" class="span-2">
              <el-input v-model="infoForm.serviceHours" maxlength="255" />
            </el-form-item>
            <el-form-item label="挂号缴费时间" class="span-2">
              <el-input v-model="infoForm.registrationHours" maxlength="255" />
            </el-form-item>
            <el-form-item label="医院简介" class="span-2">
              <el-input
                v-model="infoForm.introduction"
                type="textarea"
                :rows="6"
                maxlength="5000"
                show-word-limit
              />
            </el-form-item>
            <el-form-item label="特色服务" class="span-2">
              <el-input
                v-model="infoForm.features"
                type="textarea"
                :rows="4"
                maxlength="3000"
                placeholder="每行填写一项服务"
                show-word-limit
              />
            </el-form-item>
            <el-form-item label="到院指引" class="span-2">
              <el-input
                v-model="infoForm.transport"
                type="textarea"
                :rows="3"
                maxlength="500"
                show-word-limit
              />
            </el-form-item>
          </div>
          <el-button type="primary" :loading="infoSaving" @click="saveInfo">
            保存医院资料
          </el-button>
        </el-form>
      </el-card>
    </el-tab-pane>

    <el-tab-pane label="医院公告管理" name="announcements">
      <TablePage
        v-if="activeTab === 'announcements'"
        ref="announcementRef"
        title="医院公告"
        :fetch="fetchAnnouncements"
        :show-status="false"
        keyword-placeholder="标题 / 分类 / 摘要"
      >
        <template #toolbar>
          <el-button type="primary" @click="openCreate">新建公告</el-button>
        </template>
        <template #search="{ query }">
          <el-form-item>
            <el-select
              v-model="query.status"
              placeholder="全部状态"
              clearable
              style="width: 130px"
            >
              <el-option label="草稿" :value="1" />
              <el-option label="已发布" :value="2" />
            </el-select>
          </el-form-item>
        </template>

        <template #default="{ rows, loading }">
          <el-table v-loading="loading" :data="rows" border stripe>
            <el-table-column prop="title" label="公告标题" min-width="210" />
            <el-table-column prop="category" label="分类" width="100" />
            <el-table-column label="置顶" width="80">
              <template #default="{ row }">
                <el-tag v-if="row.isTop === 1" type="danger" size="small">置顶</el-tag>
                <span v-else class="muted">否</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.publishStatus === 2 ? 'success' : 'info'" size="small">
                  {{ row.publishStatus === 2 ? '已发布' : '草稿' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="publishTime" label="发布时间" width="170" />
            <el-table-column prop="summary" label="摘要" min-width="230" show-overflow-tooltip />
            <el-table-column prop="updateTime" label="更新时间" width="170" />
            <el-table-column label="操作" width="250" fixed="right">
              <template #default="{ row }">
                <el-button text type="primary" @click="openEdit(row)">编辑</el-button>
                <el-button text type="primary" @click="toggleTop(row)">
                  {{ row.isTop === 1 ? '取消置顶' : '置顶' }}
                </el-button>
                <el-button plain type="success" @click="togglePublish(row)">
                  {{ row.publishStatus === 2 ? '下线' : '发布' }}
                </el-button>
                <el-button type="danger" plain @click="removeAnnouncement(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </template>
      </TablePage>
    </el-tab-pane>
  </el-tabs>

  <el-dialog
    v-model="dialogVisible"
    :title="editingId ? '编辑医院公告' : '新建医院公告'"
    width="720px"
    destroy-on-close
  >
    <el-form ref="formRef" :model="announcementForm" :rules="announcementRules" label-width="90px">
      <el-form-item label="公告标题" prop="title">
        <el-input v-model="announcementForm.title" maxlength="128" show-word-limit />
      </el-form-item>
      <el-form-item label="公告分类" prop="category">
        <el-select v-model="announcementForm.category" filterable allow-create style="width: 100%">
          <el-option label="医院公告" value="医院公告" />
          <el-option label="门诊公告" value="门诊公告" />
          <el-option label="就医服务" value="就医服务" />
          <el-option label="便民服务" value="便民服务" />
          <el-option label="健康科普" value="健康科普" />
        </el-select>
      </el-form-item>
      <el-form-item label="公告摘要">
        <el-input
          v-model="announcementForm.summary"
          type="textarea"
          :rows="2"
          maxlength="500"
          show-word-limit
        />
      </el-form-item>
      <el-form-item label="公告正文" prop="content">
        <el-input
          v-model="announcementForm.content"
          type="textarea"
          :rows="9"
          placeholder="请输入完整公告内容"
        />
      </el-form-item>
      <el-form-item label="展示设置">
        <el-radio-group v-model="announcementForm.isTop">
          <el-radio :value="0">普通公告</el-radio>
          <el-radio :value="1">置顶公告</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="发布状态">
        <el-radio-group v-model="announcementForm.publishStatus">
          <el-radio :value="1">保存草稿</el-radio>
          <el-radio :value="2">立即发布</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="失效时间">
        <el-date-picker
          v-model="announcementForm.expireTime"
          type="datetime"
          placeholder="不填写则长期有效"
          value-format="YYYY-MM-DD HH:mm:ss"
          clearable
          style="width: 100%"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="saveAnnouncement">
        {{ announcementForm.publishStatus === 2 ? '保存并发布' : '保存草稿' }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0 18px;
}

.form-grid .span-2 {
  grid-column: 1 / -1;
}

.muted {
  color: #909399;
  font-size: 12px;
}

@media (max-width: 760px) {
  .form-grid {
    grid-template-columns: 1fr;
  }

  .form-grid .span-2 {
    grid-column: auto;
  }
}
</style>
