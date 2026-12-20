<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import TablePage from '../../components/TablePage.vue'
import { departmentApi, employeeApi } from '../../api/basic'

const tableRef = ref()
const formRef = ref()
const dialogVisible = ref(false)
const editingId = ref(null)
const deptOptions = ref([])

const form = reactive({
  empNo: '',
  name: '',
  gender: 1,
  title: '',
  empType: 1,
  deptId: null,
  specialty: '',
  phone: '',
  status: 1
})

const filters = reactive({ empType: undefined })

const typeOptions = [
  { value: 1, label: '医生' },
  { value: 2, label: '药师' },
  { value: 3, label: '挂号收费员' }
]

const rules = {
  empNo: [{ required: true, message: '请输入工号', trigger: 'blur' }],
  name: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  empType: [{ required: true, message: '请选择人员类型', trigger: 'change' }]
}

function typeLabel(value) {
  return typeOptions.find((item) => item.value === value)?.label || '-'
}

function fetchData(params) {
  return employeeApi.page({ ...params, empType: filters.empType })
}

function openCreate() {
  editingId.value = null
  Object.assign(form, { empNo: '', name: '', gender: 1, title: '', empType: 1, deptId: null, specialty: '', phone: '', status: 1 })
  dialogVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  Object.assign(form, {
    empNo: row.empNo,
    name: row.name,
    gender: row.gender,
    title: row.title,
    empType: row.empType,
    deptId: row.deptId,
    specialty: row.specialty,
    phone: row.phone,
    status: row.status
  })
  dialogVisible.value = true
}

async function submit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  if (editingId.value) {
    await employeeApi.update(editingId.value, { ...form })
    ElMessage.success('修改成功')
  } else {
    await employeeApi.create({ ...form })
    ElMessage.success('新增成功')
  }
  dialogVisible.value = false
  tableRef.value.load()
}

async function remove(row) {
  await ElMessageBox.confirm(`确认删除职工「${row.name}」？`, '提示', { type: 'warning' })
  await employeeApi.remove(row.id)
  ElMessage.success('删除成功')
  tableRef.value.load()
}

onMounted(async () => {
  deptOptions.value = await departmentApi.options()
})
</script>

<template>
  <TablePage ref="tableRef" title="职工管理" :fetch="fetchData" keyword-placeholder="姓名 / 工号 / 电话">
    <template #toolbar>
      <el-button v-permission="'basic:add'" type="primary" @click="openCreate">新增职工</el-button>
    </template>

    <template #search>
      <el-form-item>
        <el-select v-model="filters.empType" placeholder="全部类型" clearable style="width: 140px">
          <el-option v-for="item in typeOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
    </template>

    <template #default="{ rows, loading }">
      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="empNo" label="工号" width="110" />
        <el-table-column prop="name" label="姓名" width="110" />
        <el-table-column label="性别" width="80">
          <template #default="{ row }">{{ row.gender === 2 ? '女' : '男' }}</template>
        </el-table-column>
        <el-table-column label="类型" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.empType === 1 ? 'primary' : row.empType === 2 ? 'success' : 'warning'">
              {{ typeLabel(row.empType) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="title" label="职称" width="130" />
        <el-table-column prop="deptName" label="科室" width="110" />
        <el-table-column prop="specialty" label="专长" min-width="160" show-overflow-tooltip />
        <el-table-column prop="phone" label="电话" width="130" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? '在职' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-button v-permission="'basic:edit'" text type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button v-permission="'basic:delete'" type="danger" plain @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>
  </TablePage>

  <el-dialog v-model="dialogVisible" :title="editingId ? '编辑职工' : '新增职工'" width="560px">
    <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
      <el-form-item label="工号" prop="empNo">
        <el-input v-model="form.empNo" placeholder="如 D004" />
      </el-form-item>
      <el-form-item label="姓名" prop="name">
        <el-input v-model="form.name" />
      </el-form-item>
      <el-form-item label="性别">
        <el-radio-group v-model="form.gender">
          <el-radio :value="1">男</el-radio>
          <el-radio :value="2">女</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="人员类型" prop="empType">
        <el-select v-model="form.empType" style="width: 100%">
          <el-option v-for="item in typeOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="所属科室">
        <el-select v-model="form.deptId" placeholder="请选择科室" clearable style="width: 100%">
          <el-option v-for="dept in deptOptions" :key="dept.id" :label="dept.name" :value="dept.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="职称">
        <el-input v-model="form.title" placeholder="如 主治医师" />
      </el-form-item>
      <el-form-item label="专长">
        <el-input v-model="form.specialty" type="textarea" :rows="2" />
      </el-form-item>
      <el-form-item label="电话">
        <el-input v-model="form.phone" />
      </el-form-item>
      <el-form-item label="状态">
        <el-radio-group v-model="form.status">
          <el-radio :value="1">在职</el-radio>
          <el-radio :value="0">停用</el-radio>
        </el-radio-group>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" @click="submit">保存</el-button>
    </template>
  </el-dialog>
</template>
