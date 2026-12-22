<script setup>
import TablePage from '../../components/TablePage.vue'
import { auditApi } from '../../api/audit'

const MODULE_NAMES = {
  AUTH: '登录认证',
  CHARGE: '收费',
  PHARMACY: '药房',
  PATIENT: '患者账号',
  SYSTEM: '系统管理'
}

const ACTION_NAMES = {
  COLLECT: '收费',
  REFUND: '退费',
  REFUND_APPLY: '申请退费',
  REFUND_APPROVE: '通过退费',
  REFUND_REJECT: '驳回退费',
  DISPENSE: '发药',
  DRUG_RETURN: '退药',
  STOCK_IN: '批次入库',
  PASSWORD_CHANGE: '修改密码',
  PASSWORD_RESET: '重置密码',
  PROFILE_REBIND: '改绑档案',
  USER_PASSWORD_UPDATE: '修改账号密码',
  USER_STATUS_UPDATE: '启停账号',
  LOGIN_SUCCESS: '登录成功',
  LOGIN_FAILED: '登录失败'
}

function fetchData(params) {
  return auditApi.page(params)
}
</script>

<template>
  <TablePage
    title="关键操作审计"
    :fetch="fetchData"
    :show-status="false"
    keyword-placeholder="业务单号 / 操作人 / 摘要"
  >
    <template #search="{ query }">
      <el-form-item>
        <el-select v-model="query.moduleCode" placeholder="全部模块" clearable style="width: 130px">
          <el-option label="登录认证" value="AUTH" />
          <el-option label="收费" value="CHARGE" />
          <el-option label="药房" value="PHARMACY" />
          <el-option label="患者账号" value="PATIENT" />
          <el-option label="系统管理" value="SYSTEM" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-select v-model="query.actionCode" placeholder="全部动作" clearable style="width: 140px">
          <el-option label="收费" value="COLLECT" />
          <el-option label="退费" value="REFUND" />
          <el-option label="申请退费" value="REFUND_APPLY" />
          <el-option label="通过退费" value="REFUND_APPROVE" />
          <el-option label="驳回退费" value="REFUND_REJECT" />
          <el-option label="发药" value="DISPENSE" />
          <el-option label="退药" value="DRUG_RETURN" />
          <el-option label="批次入库" value="STOCK_IN" />
          <el-option label="修改密码" value="PASSWORD_CHANGE" />
          <el-option label="重置密码" value="PASSWORD_RESET" />
          <el-option label="改绑档案" value="PROFILE_REBIND" />
          <el-option label="修改账号密码" value="USER_PASSWORD_UPDATE" />
          <el-option label="启停账号" value="USER_STATUS_UPDATE" />
          <el-option label="登录成功" value="LOGIN_SUCCESS" />
          <el-option label="登录失败" value="LOGIN_FAILED" />
        </el-select>
      </el-form-item>
    </template>

    <template #default="{ rows, loading }">
      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="createTime" label="时间" width="170" />
        <el-table-column prop="operatorName" label="操作人" width="100" />
        <el-table-column label="模块" width="90">
          <template #default="{ row }">{{ MODULE_NAMES[row.moduleCode] || row.moduleCode }}</template>
        </el-table-column>
        <el-table-column label="动作" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.actionCode === 'REFUND' ? 'danger' : 'info'">
              {{ ACTION_NAMES[row.actionCode] || row.actionCode }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="bizNo" label="业务单号" width="180" />
        <el-table-column prop="summary" label="操作摘要" min-width="200" />
        <el-table-column prop="beforeData" label="变更前" min-width="190" />
        <el-table-column prop="afterData" label="变更后" min-width="240" />
      </el-table>
    </template>
  </TablePage>
</template>
