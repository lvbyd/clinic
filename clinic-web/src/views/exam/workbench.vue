<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import TablePage from '../../components/TablePage.vue'
import { examApi } from '../../api/exam'
import examinationPhoto from '../../assets/images/generated/examination.jpg'
import { useStaffBadgesStore } from '../../store/staffBadges'
const dialog = ref(false), current = ref(null), loading = ref(false), forms = reactive({})
const staffBadges = useStaffBadgesStore()
const statusText = { 1: '待缴费', 2: '待检查', 3: '检查中', 4: '已出报告', 5: '已取消', 6: '已退费' }
function fetchData() { return examApi.workbench({ status: 2 }).then(rows => ({ total: rows.length, records: rows })) }
function open(row) {
  current.value = row
  row.items.forEach(item => forms[item.id] = { itemId: item.itemId, resultValue: '', resultUnit: '', abnormalFlag: 0, conclusion: '' })
  dialog.value = true
}
async function submit() {
  loading.value = true
  try {
    for (const item of current.value.items) await examApi.record(current.value.order.id, forms[item.id])
    ElMessage.success('检查结果已保存')
    dialog.value = false
    staffBadges.loadBadges({ force: true, withOldest: true })
  } finally { loading.value = false }
}
onMounted(() => {})
</script>
<template>
  <div class="exam-workbench">
  <div class="exam-strip">
    <img :src="examinationPhoto" alt="检验师操作血液分析仪" width="1600" height="1066" loading="lazy" decoding="async" />
    <strong>待检查队列</strong>
  </div>
  <TablePage :fetch="fetchData" :show-keyword="false" :show-status="false" empty-title="暂无待检查单"
    empty-description="收费完成后的检查单会进入这里。">
    <template #default="{ rows, loading }">
      <el-table v-loading="loading" :data="rows">
        <el-table-column label="患者 / 项目" min-width="260">
          <template #default="{ row }"><strong>{{ row.order.orderNo }}</strong><div>{{ row.items.map(i => i.itemName).join('、') }}</div></template>
        </el-table-column>
        <el-table-column label="状态" width="110"><template #default="{ row }">{{ statusText[row.order.status] }}</template></el-table-column>
        <el-table-column label="开单时间" min-width="170" prop="order.orderedTime" />
        <el-table-column label="操作" width="130" fixed="right"><template #default="{ row }">
          <el-button v-permission="'exam:execute'" type="primary" @click="open(row)">开始检查</el-button>
        </template></el-table-column>
      </el-table>
    </template>
  </TablePage>
  <el-dialog v-model="dialog" title="录入检查结果" width="680px">
    <el-form v-for="item in current?.items || []" :key="item.id" label-width="96px">
      <el-form-item :label="item.itemName">
        <el-input v-model="forms[item.id].resultValue" placeholder="数值结果；影像/心电可留空" />
      </el-form-item>
      <el-form-item label="异常标记"><el-select v-model="forms[item.id].abnormalFlag" style="width:160px">
        <el-option label="正常" :value="0"/><el-option label="偏高" :value="1"/><el-option label="偏低" :value="2"/><el-option label="异常" :value="3"/>
      </el-select></el-form-item>
      <el-form-item label="结论"><el-input v-model="forms[item.id].conclusion" type="textarea" /></el-form-item>
    </el-form>
    <template #footer><el-button @click="dialog=false">取消</el-button><el-button type="primary" :loading="loading" @click="submit">保存报告</el-button></template>
  </el-dialog>
  </div>
</template>
<style scoped>
.exam-workbench { display:grid; gap:12px; }
.exam-strip { position:relative; height:96px; overflow:hidden; border-radius:var(--radius-card); background:var(--bg-surface); border:1px solid var(--line); }
.exam-strip img { width:100%; height:100%; object-fit:cover; object-position:center 45%; }
.exam-strip strong { position:absolute; left:20px; bottom:18px; padding:6px 10px; color:#fff; background:rgba(8,42,38,.78); border-radius:999px; font-size:14px; }
@media(max-width:680px){.exam-strip{height:80px}}
</style>
