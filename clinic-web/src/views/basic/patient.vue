<script setup>
import { reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useRouter } from 'vue-router'
import TablePage from '../../components/TablePage.vue'
import { patientApi } from '../../api/basic'
import { useUserStore } from '../../store/user'

const router = useRouter()
const userStore = useUserStore()
const tableRef = ref()
const formRef = ref()
const dialogVisible = ref(false)
const editingId = ref(null)

const form = reactive({
  name: '',
  gender: 1,
  birthday: '',
  idCard: '',
  phone: '',
  address: '',
  allergyHistory: ''
})

const rules = {
  name: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  idCard: [{ max: 18, message: '身份证号为 18 位', trigger: 'blur' }],
  phone: [{ pattern: /^1\d{10}$/, message: '就诊人联系电话格式不正确', trigger: 'blur' }]
}

function fetchData(params) {
  return patientApi.page(params)
}

function openRecords(row) {
  router.push(`/clinic/patients/${row.id}/records`)
}

function openCreate() {
  editingId.value = null
  Object.assign(form, { name: '', gender: 1, birthday: '', idCard: '', phone: '', address: '', allergyHistory: '' })
  dialogVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  Object.assign(form, {
    name: row.name,
    gender: row.gender,
    birthday: row.birthday,
    idCard: row.idCard,
    phone: row.phone,
    address: row.address,
    allergyHistory: row.allergyHistory
  })
  dialogVisible.value = true
}

async function submit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  const payload = { ...form, birthday: form.birthday || null }
  if (editingId.value) {
    await patientApi.update(editingId.value, payload)
    ElMessage.success('修改成功')
  } else {
    await patientApi.create(payload)
    ElMessage.success('新增成功')
  }
  dialogVisible.value = false
  tableRef.value.load()
}

async function remove(row) {
  await ElMessageBox.confirm(`确认删除患者「${row.name}」？`, '提示', { type: 'warning' })
  await patientApi.remove(row.id)
  ElMessage.success('删除成功')
  tableRef.value.load()
}
</script>

<template>
  <TablePage
    ref="tableRef"
    title="患者档案"
    :fetch="fetchData"
    :show-status="false"
    keyword-placeholder="姓名 / 就诊人联系电话 / 身份证"
  >
    <template #toolbar>
      <el-button v-permission="'patient:manage'" type="primary" @click="openCreate">新增患者</el-button>
    </template>

    <template #default="{ rows, loading }">
      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="name" label="姓名" width="110" />
        <el-table-column label="性别" width="80">
          <template #default="{ row }">{{ row.gender === 2 ? '女' : '男' }}</template>
        </el-table-column>
        <el-table-column prop="birthday" label="出生日期" width="130" />
        <el-table-column prop="idCard" label="身份证号" width="190" />
        <el-table-column prop="phone" label="就诊人联系电话" width="150" />
        <el-table-column prop="address" label="住址" min-width="180" show-overflow-tooltip />
        <el-table-column label="过敏史" min-width="150">
          <template #default="{ row }">
            <el-tag v-if="row.allergyHistory" type="danger" size="small">{{ row.allergyHistory }}</el-tag>
            <span v-else class="muted">无</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button v-if="userStore.hasPerm('record:view')" text type="primary" @click="openRecords(row)">病历</el-button>
            <el-button v-permission="'patient:manage'" text type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button v-permission="'patient:manage'" type="danger" plain @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>
  </TablePage>

  <el-dialog v-model="dialogVisible" :title="editingId ? '编辑患者' : '新增患者'" width="560px">
    <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
      <el-form-item label="姓名" prop="name">
        <el-input v-model="form.name" />
      </el-form-item>
      <el-form-item label="性别">
        <el-radio-group v-model="form.gender">
          <el-radio :value="1">男</el-radio>
          <el-radio :value="2">女</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="出生日期">
        <el-date-picker v-model="form.birthday" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
      </el-form-item>
      <el-form-item label="身份证号" prop="idCard">
        <el-input v-model="form.idCard" maxlength="18" />
      </el-form-item>
      <el-form-item label="就诊人联系电话" prop="phone">
        <el-input v-model="form.phone" maxlength="11" />
      </el-form-item>
      <el-form-item label="住址">
        <el-input v-model="form.address" />
      </el-form-item>
      <el-form-item label="过敏史">
        <el-input v-model="form.allergyHistory" type="textarea" :rows="2" placeholder="如 青霉素过敏" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" @click="submit">保存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.muted {
  color: #c0c4cc;
  font-size: 12px;
}
</style>
