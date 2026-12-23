<script setup>
import { reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import TablePage from '../../components/TablePage.vue'
import { departmentApi } from '../../api/basic'

const tableRef = ref()
const formRef = ref()
const dialogVisible = ref(false)
const editingId = ref(null)

const form = reactive({
  deptCode: '',
  deptName: '',
  location: '',
  phone: '',
  canReg: 1,
  sortNo: 0,
  status: 1
})

const rules = {
  deptCode: [{ required: true, message: '请输入科室编码', trigger: 'blur' }],
  deptName: [{ required: true, message: '请输入科室名称', trigger: 'blur' }]
}

function fetchData(params) {
  return departmentApi.page(params)
}

function openCreate() {
  editingId.value = null
  Object.assign(form, { deptCode: '', deptName: '', location: '', phone: '', canReg: 1, sortNo: 0, status: 1 })
  dialogVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  Object.assign(form, {
    deptCode: row.deptCode,
    deptName: row.deptName,
    location: row.location,
    phone: row.phone,
    canReg: row.canReg,
    sortNo: row.sortNo,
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
    await departmentApi.update(editingId.value, { ...form })
    ElMessage.success('修改成功')
  } else {
    await departmentApi.create({ ...form })
    ElMessage.success('新增成功')
  }
  dialogVisible.value = false
  tableRef.value.load()
}

async function remove(row) {
  await ElMessageBox.confirm(`确认删除科室「${row.deptName}」？`, '提示', { type: 'warning' })
  await departmentApi.remove(row.id)
  ElMessage.success('删除成功')
  tableRef.value.load()
}
</script>

<template>
  <TablePage ref="tableRef" title="科室管理" :fetch="fetchData" keyword-placeholder="科室名称 / 编码">
    <template #toolbar>
      <el-alert type="info" :closable="false" title="本列表包含全部科室，门户展示启用且开放挂号的临床科室（演示数据 20 个）。" />
      <el-button v-permission="'basic:add'" type="primary" @click="openCreate">新增科室</el-button>
    </template>

    <template #default="{ rows, loading }">
      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="deptCode" label="科室编码" width="120" />
        <el-table-column prop="deptName" label="科室名称" min-width="140" />
        <el-table-column prop="location" label="位置" min-width="160" />
        <el-table-column prop="phone" label="联系电话" width="150" />
        <el-table-column label="可挂号" width="90">
          <template #default="{ row }">
            <el-tag :type="row.canReg === 1 ? 'success' : 'info'" size="small">
              {{ row.canReg === 1 ? '是' : '否' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="sortNo" label="排序" width="80" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? '启用' : '停用' }}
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

  <el-dialog v-model="dialogVisible" :title="editingId ? '编辑科室' : '新增科室'" width="520px">
    <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
      <el-form-item label="科室编码" prop="deptCode">
        <el-input v-model="form.deptCode" placeholder="如 NK" />
      </el-form-item>
      <el-form-item label="科室名称" prop="deptName">
        <el-input v-model="form.deptName" placeholder="如 内科" />
      </el-form-item>
      <el-form-item label="位置">
        <el-input v-model="form.location" placeholder="如 门诊楼 1 层 101" />
      </el-form-item>
      <el-form-item label="联系电话">
        <el-input v-model="form.phone" />
      </el-form-item>
      <el-form-item label="可挂号">
        <el-switch v-model="form.canReg" :active-value="1" :inactive-value="0" />
      </el-form-item>
      <el-form-item label="排序">
        <el-input-number v-model="form.sortNo" :min="0" :max="999" />
      </el-form-item>
      <el-form-item label="状态">
        <el-radio-group v-model="form.status">
          <el-radio :value="1">启用</el-radio>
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
