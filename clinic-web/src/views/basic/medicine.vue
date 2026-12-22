<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import TablePage from '../../components/TablePage.vue'
import { medicineApi } from '../../api/basic'

const tableRef = ref()
const formRef = ref()
const dialogVisible = ref(false)
const editingId = ref(null)
const typeOptions = ref([])

const form = reactive({
  medCode: '',
  medName: '',
  genericName: '',
  spec: '',
  unit: '盒',
  type: '',
  manufacturer: '',
  prescriptionType: 2,
  price: 0,
  warnStock: 10,
  status: 1
})

const filters = reactive({ type: '' })

const rules = {
  medCode: [{ required: true, message: '请输入药品编码', trigger: 'blur' }],
  medName: [{ required: true, message: '请输入药品名称', trigger: 'blur' }],
  price: [{ required: true, message: '请输入单价', trigger: 'blur' }]
}

function fetchData(params) {
  return medicineApi.page({ ...params, type: filters.type || undefined })
}

function openCreate() {
  editingId.value = null
  Object.assign(form, {
    medCode: '', medName: '', genericName: '', spec: '', unit: '盒', type: '',
    manufacturer: '', prescriptionType: 2, price: 0, warnStock: 10, status: 1
  })
  dialogVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  Object.assign(form, {
    medCode: row.medCode,
    medName: row.medName,
    genericName: row.genericName,
    spec: row.spec,
    unit: row.unit,
    type: row.type,
    manufacturer: row.manufacturer || '',
    prescriptionType: row.prescriptionType || 2,
    price: Number(row.price),
    warnStock: row.warnStock,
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
    await medicineApi.update(editingId.value, { ...form })
    ElMessage.success('修改成功')
  } else {
    await medicineApi.create({ ...form })
    ElMessage.success('新增成功')
  }
  dialogVisible.value = false
  tableRef.value.load()
}

async function remove(row) {
  await ElMessageBox.confirm(`确认删除药品「${row.medName}」？`, '提示', { type: 'warning' })
  await medicineApi.remove(row.id)
  ElMessage.success('删除成功')
  tableRef.value.load()
}

onMounted(async () => {
  typeOptions.value = await medicineApi.types()
})
</script>

<template>
  <TablePage ref="tableRef" title="药品目录" :fetch="fetchData" keyword-placeholder="药品名称 / 编码 / 通用名 / 拼音首字母">
    <template #toolbar>
      <el-button v-permission="'basic:add'" type="primary" @click="openCreate">新增药品</el-button>
    </template>

    <template #search>
      <el-form-item>
        <el-select v-model="filters.type" placeholder="全部分类" clearable style="width: 140px">
          <el-option v-for="item in typeOptions" :key="item" :label="item" :value="item" />
        </el-select>
      </el-form-item>
    </template>

    <template #default="{ rows, loading }">
      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="medCode" label="编码" width="100" />
        <el-table-column prop="medName" label="药品名称" min-width="150" />
        <el-table-column prop="genericName" label="通用名" min-width="120" />
        <el-table-column prop="spec" label="规格" width="140" />
        <el-table-column prop="unit" label="单位" width="80" />
        <el-table-column prop="type" label="分类" width="110" />
        <el-table-column prop="manufacturer" label="厂家" min-width="150" />
        <el-table-column label="处方属性" width="95">
          <template #default="{ row }">{{ row.prescriptionType === 1 ? '处方药' : '非处方药' }}</template>
        </el-table-column>
        <el-table-column label="单价" width="100">
          <template #default="{ row }">￥{{ Number(row.price).toFixed(2) }}</template>
        </el-table-column>
        <el-table-column label="库存" width="100">
          <template #default="{ row }">
            <el-tag :type="row.stockTotal <= row.warnStock ? 'danger' : 'success'" size="small">
              {{ row.stockTotal }}
            </el-tag>
          </template>
        </el-table-column>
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

  <el-dialog v-model="dialogVisible" :title="editingId ? '编辑药品' : '新增药品'" width="560px">
    <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
      <el-form-item label="药品编码" prop="medCode">
        <el-input v-model="form.medCode" placeholder="如 M005" />
      </el-form-item>
      <el-form-item label="药品名称" prop="medName">
        <el-input v-model="form.medName" />
      </el-form-item>
      <el-form-item label="通用名">
        <el-input v-model="form.genericName" />
      </el-form-item>
      <el-form-item label="规格">
        <el-input v-model="form.spec" placeholder="如 0.25g*24粒" />
      </el-form-item>
      <el-form-item label="单位">
        <el-input v-model="form.unit" placeholder="盒 / 瓶 / 袋" />
      </el-form-item>
      <el-form-item label="分类">
        <el-input v-model="form.type" placeholder="如 抗生素" />
      </el-form-item>
      <el-form-item label="生产厂家">
        <el-input v-model="form.manufacturer" placeholder="如 哈药集团制药总厂" />
      </el-form-item>
      <el-form-item label="处方属性">
        <el-radio-group v-model="form.prescriptionType">
          <el-radio :value="1">处方药</el-radio>
          <el-radio :value="2">非处方药</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="单价" prop="price">
        <el-input-number v-model="form.price" :min="0" :precision="2" :step="1" style="width: 100%" />
      </el-form-item>
      <el-form-item label="预警库存">
        <el-input-number v-model="form.warnStock" :min="0" :step="5" style="width: 100%" />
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
