<script setup>
import TablePage from '../../components/TablePage.vue'
import { auditApi } from '../../api/audit'

const MODULE_NAMES = {
  AUTH: '登录认证',
  CHARGE: '收费',
  PHARMACY: '药房',
  PATIENT: '患者账号',
  SYSTEM: '系统管理',
  REGISTRATION: '挂号管理',
  EXAM: '检查检验',
  CLINIC: '门诊接诊'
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
  LOGIN_FAILED: '登录失败',
  USER_CREATE: '创建账号',
  USER_CREATE_BLOCKED: '拦截账号创建',
  USER_PASSWORD_RESET: '重置账号密码',
  USER_ROLE_UPDATE: '修改账号角色',
  USER_EMPLOYEE_BIND: '绑定职工账号',
  ROLE_PERMISSION_BLOCKED: '拦截越权授权',
  ROLE_ASSIGNMENT_BLOCKED: '拦截越权角色分配',
  USER_PASSWORD_CHANGE: '修改登录密码',
  USER_INITIAL_PASSWORD_CHANGE: '修改初始密码',
  ROLE_PERMISSION_UPDATE: '修改角色权限',
  SUPPLEMENT_START: '开始补充接诊',
  ARRANGE_FOLLOW_UP: '安排复诊',
  COMPLETE_VISIT: '完成就诊',
  PRESCRIBE: '开具处方',
  ORDER: '开具检查单',
  REPORT: '录入检查报告',
  EXPIRE: '挂号过期',
  RESCHEDULE: '挂号改期',
  PAYMENT_TIMEOUT_CANCEL: '未缴费超时取消'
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
          <el-option v-for="(label, code) in MODULE_NAMES" :key="code" :label="label" :value="code" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-select v-model="query.actionCode" placeholder="全部动作" clearable style="width: 140px">
          <el-option v-for="(label, code) in ACTION_NAMES" :key="code" :label="label" :value="code" />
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
