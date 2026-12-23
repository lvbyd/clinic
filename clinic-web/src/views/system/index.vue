<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import TablePage from '../../components/TablePage.vue'
import { systemApi } from '../../api/system'
import { useUserStore } from '../../store/user'

const userStore = useUserStore()
const activeTab = ref('users')
const tableRef = ref()
const roles = ref([])
const rolesLoading = ref(false)
const permissionList = ref([])
const permissionDialog = ref(false)
const permissionSaving = ref(false)
const permissionRole = ref(null)
const permissionTreeRef = ref()
const ADMIN_FORBIDDEN_PERMISSIONS = new Set([
  'menu:clinic', 'menu:exam', 'menu:dispense', 'menu:stock', 'menu:charge',
  'clinic:view', 'clinic:prescribe', 'reg:add', 'reg:cancel',
  'exam:view', 'exam:order', 'exam:execute', 'exam:report',
  'pharmacy:view', 'pharmacy:dispense', 'stock:view', 'stock:edit', 'dispense:trace',
  'charge:view', 'charge:add', 'charge:refund', 'payment:view',
  'record:edit', 'patient:manage', 'patient:self'
])
const roleDialog = ref(false)
const roleTarget = ref(null)
const roleValue = ref(null)
const PROTECTED_ROLE_CODES = new Set(['doctor', 'cashier', 'pharmacist', 'examiner'])

const pwdDialogVisible = ref(false)
const pwdSaving = ref(false)
const pwdFormRef = ref()
const pwdTarget = ref(null)
const pwdForm = reactive({
  newPassword: '',
  confirmPassword: ''
})

const pwdRules = {
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 20, message: '密码长度 6~20 位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== pwdForm.newPassword) {
          callback(new Error('两次输入的密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

const BUSINESS_ROLE_CODES = new Set(['doctor', 'pharmacist', 'cashier', 'examiner'])
const CREATABLE_ROLE_CODES = new Set(['admin', 'doctor', 'pharmacist', 'cashier', 'examiner'])
const DEFAULT_INITIAL_PASSWORD = '123456'

const createDialog = ref(false)
const createSaving = ref(false)
const createFormRef = ref()
const employeeOptions = ref([])
const employeeLoading = ref(false)
const usernameTouched = ref(false)
const createForm = reactive({
  roleId: null,
  employeeId: null,
  username: '',
  realName: '',
  phone: '',
  password: DEFAULT_INITIAL_PASSWORD
})

const creatableRoles = computed(() => roles.value.filter(role => CREATABLE_ROLE_CODES.has(role.roleCode)))
const selectedRoleCode = computed(() => roles.value.find(role => role.id === createForm.roleId)?.roleCode || '')
const requiresEmployee = computed(() => BUSINESS_ROLE_CODES.has(selectedRoleCode.value))

const createRules = {
  roleId: [{ required: true, message: '请选择角色', trigger: 'change' }],
  employeeId: [
    {
      validator: (_rule, value, callback) => {
        if (requiresEmployee.value && !value) {
          callback(new Error('该角色必须绑定职工档案'))
        } else {
          callback()
        }
      },
      trigger: 'change'
    }
  ],
  username: [
    { required: true, message: '请输入登录账号', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_]{3,32}$/, message: '仅字母、数字和下划线，3~32 位', trigger: 'blur' }
  ],
  realName: [
    {
      validator: (_rule, value, callback) => {
        if (!requiresEmployee.value && !String(value || '').trim()) {
          callback(new Error('请输入姓名'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ],
  phone: [
    { required: true, message: '请输入登录手机号', trigger: 'blur' },
    { pattern: /^1[3-9]\d{9}$/, message: '登录手机号格式不正确', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入初始密码', trigger: 'blur' },
    { min: 6, max: 20, message: '密码长度 6~20 位', trigger: 'blur' }
  ]
}

async function loadEmployeeOptions(roleCode) {
  employeeLoading.value = true
  try {
    employeeOptions.value = await systemApi.employeeOptions(roleCode) || []
  } finally {
    employeeLoading.value = false
  }
}

async function fillSuggestedUsername(roleCode) {
  const suggestion = await systemApi.suggestUsername(roleCode)
  createForm.username = suggestion.username
  usernameTouched.value = false
}

async function openCreateDialog() {
  if (!roles.value.length) {
    await loadRoles()
  }
  createForm.roleId = null
  createForm.employeeId = null
  createForm.username = ''
  createForm.realName = ''
  createForm.phone = ''
  createForm.password = DEFAULT_INITIAL_PASSWORD
  usernameTouched.value = false
  employeeOptions.value = []
  createDialog.value = true
  createFormRef.value?.clearValidate()
}

async function handleRoleChange(roleId) {
  createForm.employeeId = null
  createForm.realName = ''
  employeeOptions.value = []
  const roleCode = roles.value.find(role => role.id === roleId)?.roleCode
  if (!roleCode) {
    return
  }
  if (!usernameTouched.value) {
    await fillSuggestedUsername(roleCode)
  }
  if (BUSINESS_ROLE_CODES.has(roleCode)) {
    await loadEmployeeOptions(roleCode)
  }
}

function handleEmployeeChange(employeeId) {
  const employee = employeeOptions.value.find(item => item.id === employeeId)
  if (employee) {
    createForm.realName = employee.name
    if (!createForm.phone && employee.phone) {
      createForm.phone = employee.phone
    }
  }
}

async function submitCreate() {
  const valid = await createFormRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  createSaving.value = true
  try {
    const created = await systemApi.createUser({
      username: createForm.username.trim(),
      realName: String(createForm.realName || '').trim() || null,
      phone: createForm.phone.trim(),
      roleId: createForm.roleId,
      password: createForm.password,
      employeeId: requiresEmployee.value ? createForm.employeeId : null
    })
    const tips = [created.loginHint]
    if (created.mustChangePassword) {
      tips.push('首次登录必须修改初始密码')
    }
    ElMessage.success(`账号 ${created.username} 已创建：${tips.join('；')}`)
    createDialog.value = false
    tableRef.value?.load()
    loadRoles()
  } finally {
    createSaving.value = false
  }
}

const ROLE_TAG_TYPE = {
  admin: 'danger',
  doctor: 'primary',
  pharmacist: 'success',
  cashier: 'warning',
  examiner: 'primary',
  patient: 'info'
}

const permissionTreeData = computed(() => (permissionList.value || []).map(permission => ({
  ...permission,
  disabled: permissionRole.value?.roleCode === 'admin'
    && ADMIN_FORBIDDEN_PERMISSIONS.has(permission.permCode)
})))

function isProtectedRole(role) {
  return PROTECTED_ROLE_CODES.has(role?.roleCode)
}

const roleSaveDisabled = computed(() => {
  const targetRole = roles.value.find(role => role.id === roleValue.value)
  if (!targetRole || roleValue.value === roleTarget.value?.roleId) return true
  return isProtectedRole(targetRole)
})

function fetchUsers(params) {
  return systemApi.userPage(params)
}

async function loadRoles() {
  rolesLoading.value = true
  try {
    const [roleRows, permissions] = await Promise.all([
      systemApi.roleList(), systemApi.permissionList()
    ])
    roles.value = roleRows || []
    permissionList.value = permissions || []
  } finally {
    rolesLoading.value = false
  }
}

async function openPermissions(role) {
  permissionRole.value = role
  const ids = await systemApi.rolePermissionIds(role.id)
  const allowedIds = role.roleCode === 'admin'
    ? ids.filter(id => {
      const permission = permissionList.value.find(item => item.id === id)
      return permission && !ADMIN_FORBIDDEN_PERMISSIONS.has(permission.permCode)
    })
    : ids
  permissionDialog.value = true
  setTimeout(() => permissionTreeRef.value?.setCheckedKeys(allowedIds || []), 0)
}

async function savePermissions() {
  permissionSaving.value = true
  try {
    const ids = permissionTreeRef.value?.getCheckedKeys(false) || []
    await systemApi.saveRolePermissions(permissionRole.value.id, { permissionIds: ids })
    ElMessage.success('角色权限已保存，新请求立即生效')
    permissionDialog.value = false
    await loadRoles()
  } finally {
    permissionSaving.value = false
  }
}

function openRoleDialog(row) {
  roleTarget.value = row
  roleValue.value = row.roleId
  roleDialog.value = true
}

async function saveUserRole() {
  await systemApi.updateUserRole(roleTarget.value.id, { roleId: roleValue.value })
  ElMessage.success('用户角色已更新，重新登录后使用新角色权限')
  roleDialog.value = false
  tableRef.value?.load()
  await loadRoles()
}

function openPasswordDialog(row) {
  pwdTarget.value = row
  pwdForm.newPassword = ''
  pwdForm.confirmPassword = ''
  pwdDialogVisible.value = true
  pwdFormRef.value?.clearValidate()
}

function openSelfPasswordDialog() {
  if (!userStore.user?.id) {
    return
  }
  openPasswordDialog({
    id: userStore.user.id,
    username: userStore.user.username,
    realName: userStore.user.realName
  })
}

async function submitPassword() {
  const valid = await pwdFormRef.value.validate().catch(() => false)
  if (!valid || !pwdTarget.value) {
    return
  }
  pwdSaving.value = true
  try {
    await systemApi.updatePassword(pwdTarget.value.id, {
      newPassword: pwdForm.newPassword
    })
    ElMessage.success(`已更新账号「${pwdTarget.value.username}」的密码`)
    pwdDialogVisible.value = false
  } finally {
    pwdSaving.value = false
  }
}

async function toggleStatus(row) {
  const disabling = row.status === 1
  const actionLabel = disabling ? '禁用' : '启用'
  let message = disabling
    ? `确认禁用账号「${row.username}（${row.realName || '-'}）」？禁用后该账号将无法登录，已登录会话也将立即失效。`
    : `确认重新启用账号「${row.username}（${row.realName || '-'}）」？`
  if (disabling) {
    const check = await systemApi.disableCheck(row.id)
    if (check?.pendingRegistrationCount > 0) {
      const sample = (check.pendingRegistrations || [])
        .slice(0, 5)
        .map(item => `${item.regNo}（${item.patientName || '-'}）`)
        .join('、')
      message = `该医生名下仍有 ${check.pendingRegistrationCount} 条待接诊挂号`
        + (sample ? `：${sample}` : '')
        + '。禁用后这些挂号将无法接诊，确认继续禁用？'
    }
  }
  try {
    await ElMessageBox.confirm(message, `${actionLabel}账号`, { type: disabling ? 'warning' : 'info' })
  } catch {
    return
  }
  await systemApi.updateStatus(row.id, { status: disabling ? 0 : 1 })
  ElMessage.success(`账号已${actionLabel}`)
  tableRef.value?.load()
  loadRoles()
}

onMounted(loadRoles)
</script>

<template>
  <el-tabs v-model="activeTab" class="system-tabs">
    <el-tab-pane label="用户账号" name="users">
      <TablePage
        ref="tableRef"
        title="系统用户列表"
        :fetch="fetchUsers"
        keyword-placeholder="登录账号 / 姓名 / 登录手机号"
      >
        <template #toolbar>
          <el-button v-permission="'system:user:add'" type="success" @click="openCreateDialog">新建账号</el-button>
          <el-button type="primary" @click="openSelfPasswordDialog">修改当前账号密码</el-button>
        </template>

        <template #search="{ query }">
          <el-form-item>
            <el-select v-model="query.roleId" placeholder="全部角色" clearable style="width: 140px">
              <el-option
                v-for="role in roles"
                :key="role.id"
                :label="role.roleName"
                :value="role.id"
              />
            </el-select>
          </el-form-item>
        </template>

        <template #default="{ rows, loading }">
          <el-table v-loading="loading" :data="rows" border stripe>
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="username" label="登录账号" width="150" />
            <el-table-column prop="realName" label="姓名" width="120" />
        <el-table-column prop="phone" label="登录手机号" width="130" />
            <el-table-column label="角色" width="110">
              <template #default="{ row }">
                <el-tag size="small" :type="ROLE_TAG_TYPE[row.roleCode] || 'info'">
                  {{ row.roleName }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="绑定职工" min-width="200">
              <template #default="{ row }">
                <span v-if="row.employeeName">
                  {{ row.employeeName }}（{{ row.employeeDeptName || '-' }} · {{ row.employeeTitle || '-' }}）
                </span>
                <el-tag
                  v-else-if="BUSINESS_ROLE_CODES.has(row.roleCode)"
                  size="small"
                  type="danger"
                >
                  未绑定职工
                </el-tag>
                <span v-else>-</span>
              </template>
            </el-table-column>
            <el-table-column label="初始密码" width="100">
              <template #default="{ row }">
                <el-tag v-if="row.mustChangePassword === 1" size="small" type="warning">待改密</el-tag>
                <span v-else>-</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 1 ? 'success' : 'danger'">
                  {{ row.status === 1 ? '启用' : '停用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="createTime" label="创建时间" width="170" />
            <el-table-column prop="updateTime" label="更新时间" width="170" />
            <el-table-column label="操作" width="240" fixed="right">
              <template #default="{ row }">
                <el-button
                  text
                  type="primary"
                  @click="openPasswordDialog(row)"
                >
                  修改密码
                </el-button>
                <el-button text type="primary" @click="openRoleDialog(row)">分配角色</el-button>
                <el-button
                  plain
                  :type="row.status === 1 ? 'danger' : 'success'"
                  :disabled="row.status === 1 && row.id === userStore.user?.id"
                  @click="toggleStatus(row)"
                >
                  {{ row.status === 1 ? '禁用' : '启用' }}
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </template>
      </TablePage>
    </el-tab-pane>

    <el-tab-pane label="角色与权限" name="roles">
      <el-card shadow="never">
        <template #header>
          <div class="role-header">
            <span class="role-title">角色权限列表</span>
            <div><el-button @click="loadRoles">刷新</el-button></div>
          </div>
        </template>

        <el-table v-loading="rolesLoading" :data="roles" border stripe>
          <el-table-column prop="id" label="ID" width="70" />
          <el-table-column prop="roleCode" label="角色编码" width="120" />
          <el-table-column prop="roleName" label="角色名称" width="120">
            <template #default="{ row }">
              <el-tag size="small" :type="ROLE_TAG_TYPE[row.roleCode] || 'info'">
                {{ row.roleName }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="remark" label="说明" width="180" />
          <el-table-column prop="userCount" label="关联账号数" width="105" />
          <el-table-column label="权限码" min-width="320">
            <template #default="{ row }">
              <div class="perm-list">
                <el-tag
                  v-for="perm in row.permissions"
                  :key="perm"
                  size="small"
                  type="info"
                  effect="plain"
                >
                  {{ perm }}
                </el-tag>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="110" fixed="right">
            <template #default="{ row }">
              <el-button v-permission="'system:edit'" text type="primary" @click="openPermissions(row)">配置权限</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-card>
    </el-tab-pane>
  </el-tabs>

  <el-dialog v-model="pwdDialogVisible" title="修改账号密码" width="440px">
    <el-alert
      v-if="pwdTarget && pwdTarget.id !== userStore.user?.id"
      type="warning"
      :closable="false"
      show-icon
      title="正在重置他人密码"
      description="该操作会在操作审计中以“高风险：管理员重置他人密码”醒目标记，不会记录密码明文。"
      style="margin-bottom: 12px"
    />
    <el-form ref="pwdFormRef" :model="pwdForm" :rules="pwdRules" label-width="90px">
      <el-form-item label="目标账号">
        <span>{{ pwdTarget?.username }}（{{ pwdTarget?.realName || '-' }}）</span>
      </el-form-item>
      <el-form-item label="新密码" prop="newPassword">
        <el-input
          v-model="pwdForm.newPassword"
          type="password"
          show-password
          placeholder="请输入 6~20 位新密码"
        />
      </el-form-item>
      <el-form-item label="确认密码" prop="confirmPassword">
        <el-input
          v-model="pwdForm.confirmPassword"
          type="password"
          show-password
          placeholder="请再次输入新密码"
          @keyup.enter="submitPassword"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="pwdDialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="pwdSaving" @click="submitPassword">保存</el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="permissionDialog" :title="`配置权限 · ${permissionRole?.roleName || ''}`" width="620px">
    <el-alert v-if="permissionRole?.roleCode === 'admin'" type="warning" :closable="false"
      title="管理员是运营与只读治理角色"
      description="必须保留系统管理菜单与编辑权限；临床接诊、检查执行、药房发药、收费退费、病历编辑和患者写权限已禁用，不能重新授予。"
      style="margin-bottom:12px" />
    <el-tree
      ref="permissionTreeRef"
      :data="permissionTreeData"
      node-key="id"
      show-checkbox
      default-expand-all
      :props="{ label: item => `${item.permName}（${item.permCode}）`, children: 'children' }"
    />
    <template #footer>
      <el-button @click="permissionDialog = false">取消</el-button>
      <el-button type="primary" :loading="permissionSaving" @click="savePermissions">保存权限</el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="roleDialog" title="分配用户角色" width="420px">
    <p class="dialog-copy">账号：{{ roleTarget?.username }}（{{ roleTarget?.realName || '-' }}）</p>
    <el-alert
      type="warning"
      :closable="false"
      show-icon
      title="临床、检查、药房和收费角色不能在此授予"
      description="医生、检查师、药师和挂号收费员具有医疗或资金操作权限，包括管理员本人也不能通过修改角色获得这些岗位；本入口仅允许管理员、患者等非经办角色之间的调整。"
      style="margin-bottom:12px"
    />
    <el-select v-model="roleValue" style="width:100%">
      <el-option
        v-for="role in roles"
        :key="role.id"
        :label="isProtectedRole(role) ? `${role.roleName}（禁止授予）` : role.roleName"
        :value="role.id"
        :disabled="isProtectedRole(role)"
      />
    </el-select>
    <p class="dialog-copy">角色变更在用户重新登录后生效；经办岗位只能由受控初始化或人事流程配置。</p>
    <template #footer>
      <el-button @click="roleDialog = false">取消</el-button>
      <el-button type="primary" :disabled="roleSaveDisabled" @click="saveUserRole">保存角色</el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="createDialog" title="新建账号" width="520px">
    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="创建与绑定全程写入操作审计"
      description="医生、药师、检验师和挂号收费员账号必须绑定未绑定账号的在职职工；患者账号请走自助注册或窗口建档。"
      style="margin-bottom: 12px"
    />
    <el-form ref="createFormRef" :model="createForm" :rules="createRules" label-width="96px">
      <el-form-item label="角色" prop="roleId">
        <el-select
          v-model="createForm.roleId"
          placeholder="请选择角色"
          style="width: 100%"
          @change="handleRoleChange"
        >
          <el-option
            v-for="role in creatableRoles"
            :key="role.id"
            :label="role.roleName"
            :value="role.id"
          />
        </el-select>
      </el-form-item>
      <el-form-item v-if="requiresEmployee" label="绑定职工" prop="employeeId">
        <el-select
          v-model="createForm.employeeId"
          placeholder="仅列出未绑定账号的在职职工"
          filterable
          :loading="employeeLoading"
          style="width: 100%"
          @change="handleEmployeeChange"
        >
          <el-option
            v-for="employee in employeeOptions"
            :key="employee.id"
            :label="`${employee.name}（${employee.deptName || '-'} · ${employee.title || '-'}）`"
            :value="employee.id"
          />
        </el-select>
        <p v-if="!employeeLoading && !employeeOptions.length" class="dialog-copy">
          当前角色没有可绑定的在职职工，请先在职工管理中新增职工。
        </p>
      </el-form-item>
      <el-form-item label="登录账号" prop="username">
        <el-input
          v-model="createForm.username"
          placeholder="选择角色后自动建议，可修改"
          @input="usernameTouched = true"
        />
      </el-form-item>
      <el-form-item label="姓名" prop="realName">
        <el-input
          v-model="createForm.realName"
          :disabled="requiresEmployee"
          placeholder="绑定职工时自动取职工姓名"
        />
      </el-form-item>
      <el-form-item label="登录手机号" prop="phone">
        <el-input v-model="createForm.phone" maxlength="11" placeholder="11 位登录手机号，不可与已有账号重复" />
      </el-form-item>
      <el-form-item label="初始密码" prop="password">
        <el-input v-model="createForm.password" type="password" show-password placeholder="默认 123456，可修改" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="createDialog = false">取消</el-button>
      <el-button type="primary" :loading="createSaving" @click="submitCreate">创建并绑定</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.role-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.role-title {
  font-size: 15px;
  font-weight: 600;
}

.perm-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.dialog-copy { color: var(--ink-secondary); font-size: 13px; line-height: 1.6; }
</style>
