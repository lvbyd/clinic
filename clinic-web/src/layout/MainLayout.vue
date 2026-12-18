<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '../store/user'
import { useStaffBadgesStore } from '../store/staffBadges'
import { usePatientStore } from '../store/patient'
import { usePatientNotificationStore } from '../store/patientNotifications'
import clinicEmblem from '../assets/images/clinic-emblem.svg'
import BackButton from '../components/BackButton.vue'

const store = useUserStore()
const staffBadges = useStaffBadgesStore()
const patientStore = usePatientStore()
const patientNotificationStore = usePatientNotificationStore()
const route = useRoute()
const router = useRouter()
const collapsed = ref(false)
const patientMenuOpen = ref(false)
const patientCareOpen = ref(false)
const patientCarePinned = ref(false)
const elderMode = ref(localStorage.getItem('clinic_elder_mode') === '1')
const staffMenuOpen = ref(false)
const patientMenuButton = ref()
const patientMenu = ref()
const patientCareMenu = ref()
const staffMenuButton = ref()
const staffMenuClose = ref()
const staffMenuRef = ref()
const PATIENT_CARE_CLOSE_DELAY = 200
let patientCareCloseTimer

const STAFF_MENU_GROUPS = [
  {
    key: 'operations', title: '运营管理',
    icon: ['M4 18V9M10 18V5M16 18v-7M2 20h20'],
    paths: ['/schedule', '/registration', '/charge', '/report']
  },
  {
    key: 'medical', title: '医疗业务',
    icon: ['M12 5v14M5 12h14', 'M4 4h16v16H4z'],
    paths: ['/clinic/queue', '/doctor/care', '/exam/workbench', '/pharmacy/dispense', '/pharmacy/stock']
  },
  {
    key: 'resources', title: '医疗资源',
    icon: ['M4 20V8l8-4 8 4v12', 'M8 20v-6h8v6'],
    paths: ['/hospital', '/basic/department', '/basic/employee', '/basic/medicine']
  },
  {
    key: 'patient-audit', title: '患者与审计',
    icon: ['M7 4h10v16H7z', 'M10 8h4M10 12h4M10 16h4'],
    paths: ['/basic/patient', '/audit']
  },
  {
    key: 'system', title: '系统管理',
    icon: ['M12 15.5a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7Z',
      'M19 13.5v-3l-2-.6-.7-1.7 1.1-1.8-2.1-2.1-1.8 1.1-1.7-.7L11 2.5H8'],
    paths: ['/system']
  }
]
const openStaffGroups = ref(readStaffGroupState())

const patientNavigation = [
  { label: '首页', path: '/patient/home' },
  { label: '医院信息', path: '/patient/hospital' },
  { label: '在线挂号', path: '/patient/booking' }
]
const patientCareNavigation = [
  { label: '我的挂号', path: '/patient/appointments' },
  { label: '缴费取药', path: '/patient/prescriptions' },
  { label: '检查报告', path: '/patient/exams' },
  { label: '我的病历', path: '/patient/records' },
  { label: '医生处方单', path: '/patient/slips' }
]
const patientProfileNavigation = { label: '个人中心', path: '/patient/profile' }
const patientHealthNavigation = [
  { label: '症状自查', path: '/patient/triage' },
  { label: '自助开单', path: '/patient/self-exam' },
  { label: '在线复诊', path: '/patient/consultation' },
  { label: '健康档案', path: '/patient/archive' }
]
const patientAllNavigation = [
  ...patientNavigation,
  ...patientHealthNavigation,
  { label: '电子就诊卡', path: '/patient/card' },
  { label: '就诊人管理', path: '/patient/family' },
  { label: '消息中心', path: '/patient/notifications' },
  patientProfileNavigation
]
const isPatientCareRoute = computed(() =>
  patientCareNavigation.some((item) => route.path === item.path
    || route.path.startsWith(`${item.path}/`))
)

function reloadElderMode() {
  elderMode.value = localStorage.getItem('clinic_elder_mode') === '1'
}

function switchPatient(value) {
  patientStore.select(value)
  window.location.reload()
}

async function refreshPatientShell() {
  if (!store.isPatient) return
  const [, notificationResult] = await Promise.allSettled([
    patientStore.load({ silent: true }),
    patientNotificationStore.refresh()
  ])
  if (notificationResult.status === 'rejected') {
    patientNotificationStore.reset()
  }
}

const staffIcons = {
  '/dashboard': ['M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z'],
  '/registration': ['M8 5H6a2 2 0 0 0-2 2v11a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-2M9 3h6v4H9zM8 12h8M8 16h5'],
  '/schedule': ['M5 5h14a2 2 0 0 1 2 2v12H3V7a2 2 0 0 1 2-2ZM7 3v4M17 3v4M3 10h18M8 14h3M13 14h3'],
  '/clinic/queue': ['M7 8a3 3 0 1 0 0-6 3 3 0 0 0 0 6ZM2.5 20v-3a4.5 4.5 0 0 1 9 0v3M16 8h5M16 12h4M16 16h6'],
  '/pharmacy/dispense': ['M8 4h8v5H8zM5 9h14v11H5zM9 14h6M12 11v6'],
  '/pharmacy/stock': ['M3 7.5 12 3l9 4.5-9 4.5zM3 7.5v9l9 4.5 9-4.5v-9M12 12v9M7.5 5.2l9 4.5'],
  '/charge': ['M4 6h16v13H4zM7 6V4h10v2M4 10h16M15 15h2M8 15h3'],
  '/report': ['M4 20V4M4 20h16M8 16v-5M12 16V7M16 16V9M20 16v-3'],
  '/audit': ['M12 3 4.5 6v5.5c0 4.6 3 8 7.5 9.5 4.5-1.5 7.5-4.9 7.5-9.5V6zM8.5 12.2l2.3 2.3 4.8-5'],
  '/hospital': ['M4 21V8.5L12 3l8 5.5V21M8 21v-6h8v6M9 10h6M12 7v6'],
  '/basic/department': ['M4 8 12 4l8 4-8 4zM4 12l8 4 8-4M4 16l8 4 8-4'],
  '/basic/employee': ['M12 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8ZM4 21a8 8 0 0 1 16 0'],
  '/basic/medicine': ['M7.5 17.5 17 8a3.5 3.5 0 0 0-5-5L2.5 12.5a3.5 3.5 0 0 0 5 5ZM7 8l9 9M14 5l5 5'],
  '/basic/patient': ['M9 10a3 3 0 1 0 0-6 3 3 0 0 0 0 6ZM3 20v-2a5 5 0 0 1 10 0v2M17 10a2.5 2.5 0 1 0 0-5M17 13a4 4 0 0 1 4 4v3'],
  '/system': ['M12 15.5a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7ZM19 13.5v-3l-2-.6-.7-1.7 1.1-1.8-2.1-2.1-1.8 1.1-1.7-.7L11 2.5H8l-.6 2.2-1.7.7-1.8-1.1-2.1 2.1 1.1 1.8-.7 1.7-2.2.6v3l2.2.6.7 1.7-1.1 1.8 2.1 2.1 1.8-1.1 1.7.7.6 2.2h3l.6-2.2 1.7-.7 1.8 1.1 2.1-2.1-1.1-1.8.7-1.7z']
}

function staffGroupStorageKey() {
  return `clinic:menu-groups:${store.user?.roleCode || 'staff'}`
}

function readStaffGroupState() {
  try {
    const saved = JSON.parse(localStorage.getItem(staffGroupStorageKey()) || '[]')
    return Array.isArray(saved) ? saved.filter(value => typeof value === 'string') : []
  } catch {
    return []
  }
}

function saveStaffGroupState() {
  localStorage.setItem(staffGroupStorageKey(), JSON.stringify(openStaffGroups.value))
}

function setStaffGroupOpen(groupKey, open) {
  const next = new Set(openStaffGroups.value)
  if (open) next.add(groupKey)
  else next.delete(groupKey)
  openStaffGroups.value = [...next]
  saveStaffGroupState()
}

function toggleStaffGroupFromClick(event, groupKey) {
  if (!event.target.closest?.('.el-sub-menu__title')) return
  event.preventDefault()
  event.stopPropagation()
  const open = !openStaffGroups.value.includes(groupKey)
  setStaffGroupOpen(groupKey, open)
  nextTick(() => {
    if (open) staffMenuRef.value?.open?.(groupKey)
    else staffMenuRef.value?.close?.(groupKey)
  })
}

const staffMenus = computed(() => {
  const menus = [...(store.menus || [])]
  if (store.user?.roleCode === 'doctor' && !menus.some(menu => menu.path === '/doctor/care')) {
    menus.push({ path: '/doctor/care', title: '随诊与评价' })
  }
  return menus
})
const dashboardMenus = computed(() => staffMenus.value.filter(menu => menu.path === '/dashboard'))
const groupedStaffMenus = computed(() => {
  const consumed = new Set(dashboardMenus.value.map(menu => menu.path))
  const groups = STAFF_MENU_GROUPS.map(group => {
    group.paths.forEach(path => consumed.add(path))
    return {
      ...group,
      menus: staffMenus.value
        .filter(menu => group.paths.includes(menu.path))
        .sort((a, b) => group.paths.indexOf(a.path) - group.paths.indexOf(b.path))
    }
  }).filter(group => group.menus.length)
  const remaining = staffMenus.value.filter(menu => !consumed.has(menu.path))
  if (remaining.length) {
    groups.push({
      key: 'other', title: '其他功能', icon: STAFF_MENU_GROUPS[0].icon, menus: remaining
    })
  }
  return groups
})
const activeStaffMenuPath = computed(() => {
  const path = route.path
  if (path.startsWith('/dashboard')) return '/dashboard'
  const exact = staffMenus.value.find(menu => path === menu.path || path.startsWith(`${menu.path}/`))
  if (exact) return exact.path
  if (path.startsWith('/clinic/')) {
    return staffMenus.value.some(menu => menu.path === '/clinic/queue') ? '/clinic/queue'
      : staffMenus.value.some(menu => menu.path === '/basic/patient') ? '/basic/patient' : ''
  }
  return ''
})
const activeStaffGroup = computed(() => groupedStaffMenus.value
  .find(group => group.menus.some(menu => menu.path === activeStaffMenuPath.value)))

function revealActiveStaffGroup() {
  const group = activeStaffGroup.value
  if (!group) return
  if (!openStaffGroups.value.includes(group.key)) {
    openStaffGroups.value = [...openStaffGroups.value, group.key]
    saveStaffGroupState()
  }
  nextTick(() => staffMenuRef.value?.open?.(group.key))
}

function menuIcon(path) {
  return staffIcons[path] || staffIcons['/dashboard']
}

function menuBadge(path) {
  const counts = staffBadges.counts
  let count
  if (path === '/clinic/queue') count = counts.waiting
  if (path === '/charge') {
    if (counts.pendingCharge == null && counts.pendingRefunds == null) return ''
    count = Number(counts.pendingCharge || 0) + Number(counts.pendingRefunds || 0)
  }
  if (path === '/pharmacy/dispense') count = counts.dispense
  if (path === '/pharmacy/stock') count = counts.lowStock
  if (path === '/exam/workbench') count = counts.examWaiting
  if (count == null || count <= 0) return ''
  return count > 99 ? '99+' : String(count)
}

function menuBadgeLabel(path) {
  const labels = {
    '/clinic/queue': '待接诊',
    '/charge': '待收费与退费审核',
    '/pharmacy/dispense': '待发药',
    '/pharmacy/stock': '库存预警'
    ,'/exam/workbench': '待检查'
  }
  return `${labels[path] || '待办'} ${menuBadge(path)}${path === '/clinic/queue' ? ' 人' : ' 项'}`
}

function refreshBadgesWhenVisible() {
  if (document.visibilityState !== 'visible') return
  if (store.isPatient) {
    patientNotificationStore.refresh().catch(() => {})
  } else {
    staffBadges.loadBadges({ withOldest: true })
  }
}

const currentTitle = computed(() => route.meta.title || '工作台')
const patientInitial = computed(() => store.displayName?.trim().slice(0, 1) || '患')

function logout() {
  store.reset()
  patientStore.reset()
  patientNotificationStore.reset()
  router.replace('/login')
}

function clearPatientCareTimer() {
  if (patientCareCloseTimer) {
    window.clearTimeout(patientCareCloseTimer)
    patientCareCloseTimer = undefined
  }
}

function closePatientCare(restoreFocus = false) {
  clearPatientCareTimer()
  patientCareOpen.value = false
  patientCarePinned.value = false
  if (restoreFocus) {
    nextTick(() => patientCareMenu.value?.querySelector('.patient-care-trigger')?.focus())
  }
}

function openPatientCareByHover() {
  clearPatientCareTimer()
  patientCareOpen.value = true
}

function schedulePatientCareClose() {
  if (patientCarePinned.value) return
  clearPatientCareTimer()
  patientCareCloseTimer = window.setTimeout(() => {
    if (!patientCarePinned.value) {
      patientCareOpen.value = false
    }
  }, PATIENT_CARE_CLOSE_DELAY)
}

function togglePatientCareByClick() {
  clearPatientCareTimer()
  if (patientMenuOpen.value) closePatientMenu()
  if (patientCareOpen.value && patientCarePinned.value) {
    closePatientCare()
    return
  }
  patientCareOpen.value = true
  patientCarePinned.value = true
}

function togglePatientMobileMenu() {
  if (patientMenuOpen.value) {
    closePatientMenu()
  } else {
    closePatientCare()
    patientMenuOpen.value = true
  }
}

function handlePatientCareFocusOut(event) {
  if (event.currentTarget.contains(event.relatedTarget)) return
  closePatientCare()
}

function handlePatientCareKeydown(event) {
  if (event.key === 'Escape') {
    if (patientCareOpen.value) {
      event.preventDefault()
      event.stopPropagation()
      closePatientCare(true)
    }
    return
  }
  if (!['ArrowDown', 'ArrowUp', 'Home', 'End'].includes(event.key)) return
  if (!patientCareOpen.value) {
    patientCareOpen.value = true
    patientCarePinned.value = true
  }
  const links = [...(patientCareMenu.value?.querySelectorAll('.patient-care-link') || [])]
  if (!links.length) return
  event.preventDefault()
  const current = links.indexOf(document.activeElement)
  let nextIndex
  if (event.key === 'Home') nextIndex = 0
  else if (event.key === 'End') nextIndex = links.length - 1
  else if (event.key === 'ArrowUp') nextIndex = current <= 0 ? links.length - 1 : current - 1
  else nextIndex = current < 0 || current === links.length - 1 ? 0 : current + 1
  links[nextIndex].focus()
}

function handlePatientCareOutside(event) {
  if (patientCareOpen.value && !patientCareMenu.value?.contains(event.target)) {
    closePatientCare()
  }
}

function closePatientMenu(restoreFocus = false) {
  patientMenuOpen.value = false
  if (restoreFocus) {
    nextTick(() => patientMenuButton.value?.focus())
  }
}

function closeStaffMenu(restoreFocus = false) {
  staffMenuOpen.value = false
  if (restoreFocus) {
    nextTick(() => staffMenuButton.value?.focus())
  }
}

function handlePatientMenuKeydown(event) {
  if (!patientMenuOpen.value) {
    return
  }
  if (event.key === 'Escape') {
    event.preventDefault()
    closePatientMenu(true)
    return
  }
  if (event.key !== 'Tab') {
    return
  }

  const focusable = [
    patientMenuButton.value,
    ...(patientMenu.value?.querySelectorAll('a, button') || [])
  ].filter(Boolean)
  const first = focusable[0]
  const last = focusable[focusable.length - 1]

  if (event.shiftKey && document.activeElement === first) {
    event.preventDefault()
    last?.focus()
  } else if (!event.shiftKey && document.activeElement === last) {
    event.preventDefault()
    first?.focus()
  }
}

watch(
  () => route.fullPath,
  () => {
    closePatientMenu()
    closePatientCare()
    staffMenuOpen.value = false
    revealActiveStaffGroup()
    if (store.isPatient) {
      patientNotificationStore.refresh().catch(() => {})
    }
  }
)

watch(patientMenuOpen, async (open) => {
  document.body.style.overflow = open ? 'hidden' : ''
  if (open) {
    await nextTick()
    patientMenu.value?.querySelector('.patient-mobile-link')?.focus()
  }
})

watch(staffMenuOpen, async (open) => {
  if (!patientMenuOpen.value) {
    document.body.style.overflow = open ? 'hidden' : ''
  }
  if (open) {
    await nextTick()
    staffMenuClose.value?.focus()
  }
})

onBeforeUnmount(() => {
  document.body.style.overflow = ''
  clearPatientCareTimer()
  document.removeEventListener('pointerdown', handlePatientCareOutside)
  window.clearInterval(staffBadgeTimer)
  document.removeEventListener('visibilitychange', refreshBadgesWhenVisible)
  window.removeEventListener('clinic-elder-change', reloadElderMode)
})

let staffBadgeTimer

onMounted(() => {
  if (store.isPatient) {
    refreshPatientShell()
    window.addEventListener('clinic-elder-change', reloadElderMode)
    document.addEventListener('pointerdown', handlePatientCareOutside)
    document.addEventListener('visibilitychange', refreshBadgesWhenVisible)
    return
  }
  revealActiveStaffGroup()
  staffBadges.loadBadges({ withOldest: true })
  staffBadgeTimer = window.setInterval(() => {
    staffBadges.loadBadges({ force: true, withOldest: true })
  }, 5 * 60 * 1000)
  document.addEventListener('visibilitychange', refreshBadgesWhenVisible)
})
</script>

<template>
  <div v-if="store.isPatient" class="patient-shell" :class="{ 'is-elder': elderMode }">
    <header class="patient-header" @keydown="handlePatientMenuKeydown">
      <div class="patient-header-inner">
        <button
          type="button"
          class="patient-brand"
          aria-label="返回患者首页"
          @click="router.push('/patient/home')"
        >
          <img :src="clinicEmblem" alt="" class="patient-logo" />
          <span class="patient-brand-copy">
            <strong>社区医院门诊</strong>
            <small>患者服务</small>
          </span>
        </button>

        <nav class="patient-nav" aria-label="患者端主导航">
          <RouterLink
            v-for="item in patientNavigation"
            :key="item.path"
            :to="item.path"
            class="patient-nav-link"
            :class="{ 'is-active': route.path === item.path }"
          >
            {{ item.label }}
          </RouterLink>
          <div
            ref="patientCareMenu"
            class="patient-care-menu"
            @pointerenter="(event) => { if (event.pointerType === 'mouse') openPatientCareByHover() }"
            @pointerleave="(event) => { if (event.pointerType === 'mouse') schedulePatientCareClose() }"
            @focusout="handlePatientCareFocusOut"
            @keydown="handlePatientCareKeydown"
          >
            <button
              type="button"
              class="patient-nav-link patient-care-trigger"
              :class="{ 'is-active': isPatientCareRoute }"
              :aria-expanded="patientCareOpen"
              aria-haspopup="true"
              aria-controls="patient-care-dropdown"
              @click="togglePatientCareByClick"
            >
              我的就医 <span aria-hidden="true">⌄</span>
            </button>
            <Transition name="patient-care">
              <div
                v-if="patientCareOpen"
                id="patient-care-dropdown"
                class="patient-care-dropdown"
                role="menu"
                aria-label="我的就医"
              >
                <RouterLink
                  v-for="item in patientCareNavigation"
                  :key="item.path"
                  :to="item.path"
                  class="patient-care-link"
                  :class="{ 'is-active': route.path === item.path || route.path.startsWith(`${item.path}/`) }"
                  :aria-current="route.path === item.path || route.path.startsWith(`${item.path}/`) ? 'page' : undefined"
                  role="menuitem"
                  @click="closePatientCare()"
                >
                  {{ item.label }}
                </RouterLink>
              </div>
            </Transition>
          </div>
          <RouterLink :to="patientProfileNavigation.path" class="patient-nav-link patient-profile-link"
            :class="{ 'is-active': route.path === patientProfileNavigation.path }">
            {{ patientProfileNavigation.label }}
          </RouterLink>
        </nav>

        <div class="patient-header-actions">
          <label class="patient-selector">
            <span>当前就诊人</span>
            <select
              :value="patientStore.selectedPatientId"
              aria-label="切换当前就诊人"
              @change="switchPatient($event.target.value)"
            >
              <option v-for="person in patientStore.family" :key="person.patientId" :value="person.patientId">
                {{ person.name }}（{{ person.relation }}）
              </option>
            </select>
          </label>
          <button
            type="button"
            class="patient-bell"
            :class="{ 'is-active': route.path === '/patient/notifications' }"
            :aria-label="patientNotificationStore.total ? `消息，${patientNotificationStore.total} 条未读` : '消息'"
            @click="router.push('/patient/notifications')"
          >
            <svg viewBox="0 0 24 24" aria-hidden="true">
              <path d="M6 9a6 6 0 0 1 12 0c0 7 3 7 3 8H3c0-1 3-1 3-8ZM10 21h4" />
            </svg>
            <span class="patient-bell-label">消息</span>
            <b v-if="patientNotificationStore.total">{{ patientNotificationStore.badgeText }}</b>
          </button>
          <button
            type="button"
            class="patient-account"
            aria-label="打开个人中心"
            @click="router.push('/patient/profile')"
          >
            <span class="patient-avatar">{{ patientInitial }}</span>
            <span class="patient-account-copy">
              <strong>{{ store.displayName || '患者' }}</strong>
              <small>{{ store.roleName || '已登录' }}</small>
            </span>
          </button>
          <button type="button" class="patient-logout" @click="logout">退出</button>
          <button
            ref="patientMenuButton"
            type="button"
            class="patient-menu-button"
            :aria-expanded="patientMenuOpen"
            aria-controls="patient-mobile-nav"
            :aria-label="patientMenuOpen ? '关闭导航菜单' : '打开导航菜单'"
            @click="togglePatientMobileMenu"
          >
            <span />
            <span />
            <span />
          </button>
        </div>
      </div>

      <Transition name="patient-menu">
        <nav
          v-if="patientMenuOpen"
          ref="patientMenu"
          id="patient-mobile-nav"
          class="patient-mobile-nav"
          aria-label="患者端移动导航"
        >
          <RouterLink
            v-for="item in patientAllNavigation"
            :key="item.path"
            :to="item.path"
            class="patient-mobile-link"
            :class="{ 'is-active': route.path === item.path }"
            :aria-current="route.path === item.path ? 'page' : undefined"
          >
            <span>{{ item.label }}</span>
            <span aria-hidden="true">→</span>
          </RouterLink>
          <button type="button" class="patient-mobile-logout" @click="logout">退出当前账号</button>
        </nav>
      </Transition>
    </header>

    <div
      v-if="patientMenuOpen"
      class="patient-menu-backdrop"
      aria-hidden="true"
      @click="closePatientMenu()"
    />

    <RouterLink
      v-if="route.path !== '/patient/ai'"
      to="/patient/ai"
      class="patient-ai-fab"
      aria-label="打开 AI 健康助手"
    >
      <span class="patient-ai-fab-mark" aria-hidden="true">AI</span>
      <span>健康助手</span>
    </RouterLink>

    <main class="patient-main">
      <div class="patient-main-inner">
        <BackButton
          v-if="route.meta.parent"
          :label="route.meta.backLabel || '返回'"
        />
        <router-view />
      </div>
    </main>
  </div>

  <el-container v-else class="layout" @keydown.esc="closeStaffMenu(true)">
    <el-aside
      id="staff-main-nav"
      :width="collapsed ? '68px' : '228px'"
      class="aside"
      :class="{ 'is-mobile-open': staffMenuOpen }"
    >
      <div class="logo" :class="{ collapsed }">
        <img :src="clinicEmblem" alt="" class="logo-mark" />
        <div v-if="!collapsed" class="logo-text">
          <strong>社区医院门诊</strong>
          <span>诊疗与药房系统</span>
        </div>
        <button
          ref="staffMenuClose"
          type="button"
          class="aside-mobile-close"
          aria-label="关闭导航菜单"
          @click="closeStaffMenu(true)"
        >
          <svg viewBox="0 0 20 20" aria-hidden="true">
            <path d="m5 5 10 10M15 5 5 15" />
          </svg>
        </button>
      </div>

      <el-scrollbar class="menu-scroll">
        <el-menu
          ref="staffMenuRef"
          :default-active="activeStaffMenuPath"
          :default-openeds="openStaffGroups"
          :collapse="collapsed"
          :collapse-transition="false"
          router
          class="menu"
          @select="staffMenuOpen = false"
        >
          <el-menu-item v-for="menu in dashboardMenus" :key="menu.path" :index="menu.path">
            <span class="menu-icon" aria-hidden="true">
              <svg viewBox="0 0 24 24">
                <path v-for="path in menuIcon(menu.path)" :key="path" :d="path" />
              </svg>
            </span>
            <template #title>{{ menu.title }}</template>
            <span
              v-if="menuBadge(menu.path)"
              class="menu-badge"
              role="status"
              :aria-label="menuBadgeLabel(menu.path)"
            >
              {{ menuBadge(menu.path) }}
            </span>
          </el-menu-item>

          <el-sub-menu
            v-for="group in groupedStaffMenus"
            :key="group.key"
            :index="group.key"
            @click.capture="toggleStaffGroupFromClick($event, group.key)"
          >
            <template #title>
              <span class="menu-icon" aria-hidden="true">
                <svg viewBox="0 0 24 24">
                  <path v-for="path in group.icon" :key="path" :d="path" />
                </svg>
              </span>
              <span>{{ group.title }}</span>
            </template>
            <el-menu-item v-for="menu in group.menus" :key="menu.path" :index="menu.path">
              <span class="menu-icon" aria-hidden="true">
                <svg viewBox="0 0 24 24">
                  <path v-for="path in menuIcon(menu.path)" :key="path" :d="path" />
                </svg>
              </span>
              <template #title>{{ menu.title }}</template>
              <span
                v-if="menuBadge(menu.path)"
                class="menu-badge"
                role="status"
                :aria-label="menuBadgeLabel(menu.path)"
              >
                {{ menuBadge(menu.path) }}
              </span>
            </el-menu-item>
          </el-sub-menu>
        </el-menu>
      </el-scrollbar>

      <div v-if="!collapsed" class="aside-foot">
        <span class="foot-role">{{ store.roleName || '已登录' }}</span>
        <span class="foot-user">{{ store.displayName }}</span>
      </div>
    </el-aside>

    <div
      v-if="staffMenuOpen"
      class="staff-menu-backdrop"
      aria-hidden="true"
      @click="closeStaffMenu(true)"
    />

    <el-container class="shell-right">
      <el-header class="header">
        <div class="header-left">
          <button
            ref="staffMenuButton"
            type="button"
            class="mobile-staff-menu-button"
            :aria-expanded="staffMenuOpen"
            aria-controls="staff-main-nav"
            :aria-label="staffMenuOpen ? '关闭导航菜单' : '打开导航菜单'"
            @click="staffMenuOpen ? closeStaffMenu(true) : (staffMenuOpen = true)"
          >
            <svg viewBox="0 0 20 20" aria-hidden="true">
              <path d="M3 5.5h14M3 10h14M3 14.5h14" />
            </svg>
          </button>
          <button
            type="button"
            class="collapse-btn"
            :aria-label="collapsed ? '展开侧栏' : '折叠侧栏'"
            @click="collapsed = !collapsed"
          >
            <svg viewBox="0 0 20 20" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.6">
              <rect x="2.5" y="3.5" width="15" height="13" rx="2.5" />
              <line x1="7.5" y1="3.5" x2="7.5" y2="16.5" />
            </svg>
          </button>
          <div class="title-group">
            <span class="page-kicker">社区医院 · 多岗位工作区</span>
            <h1 class="page-title">{{ currentTitle }}</h1>
          </div>
        </div>

        <div class="header-right">
          <div class="user-pill">
            <span v-if="store.roleName" class="role-badge">{{ store.roleName }}</span>
            <span class="user-name">{{ store.displayName }}</span>
          </div>
          <el-button link class="logout-btn" @click="logout">退出登录</el-button>
        </div>
      </el-header>

      <el-main class="main">
        <div class="main-inner">
          <BackButton
            v-if="route.meta.parent"
            :label="route.meta.backLabel || '返回'"
          />
          <router-view />
        </div>
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
/* Patient portal: a separate, top-navigated product surface */
.patient-shell {
  min-height: 100vh;
  color: var(--patient-ink);
  background: var(--patient-canvas);
}

.patient-header {
  position: sticky;
  z-index: 80;
  top: 0;
  border-bottom: 1px solid rgba(11, 61, 145, 0.1);
  background: rgba(255, 255, 255, 0.96);
  backdrop-filter: blur(18px);
}

.patient-header-inner {
  display: flex;
  align-items: center;
  gap: 20px;
  width: min(100% - 40px, 1320px);
  min-height: 74px;
  margin: 0 auto;
}

.patient-brand,
.patient-account,
.patient-logout,
.patient-menu-button,
.patient-mobile-link,
.patient-mobile-logout {
  font: inherit;
  cursor: pointer;
}

.patient-brand {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  gap: 10px;
  padding: 0;
  color: inherit;
  text-align: left;
  background: transparent;
  border: 0;
}

.patient-logo {
  width: 38px;
  height: 38px;
}

.patient-brand-copy,
.patient-account-copy {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
}

.patient-brand-copy strong {
  font-size: 15px;
  font-weight: 700;
  letter-spacing: -0.02em;
}

.patient-brand-copy small,
.patient-account-copy small {
  margin-top: 3px;
  color: var(--patient-muted);
  font-size: 12px;
}

.patient-nav {
  display: flex;
  min-width: 0;
  flex: 1 1 auto;
  align-items: center;
  justify-content: center;
  gap: 2px;
}

.patient-nav-link {
  position: relative;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 44px;
  padding: 0 10px;
  color: var(--patient-muted-strong);
  border-radius: 10px;
  font-size: 14px;
  font-weight: 560;
  text-decoration: none;
  white-space: nowrap;
  transition: color 0.18s ease, background-color 0.18s ease, transform 0.18s ease;
}

.patient-nav-link:hover {
  color: var(--patient-teal);
  background: var(--patient-teal-wash);
}

.patient-nav-link:active {
  transform: translateY(1px);
}

.patient-nav-link.is-active {
  color: var(--patient-teal);
  background: var(--patient-teal-wash);
  font-weight: 700;
}

.patient-nav-link.is-active::after {
  position: absolute;
  bottom: -16px;
  left: 50%;
  width: 18px;
  height: 3px;
  background: var(--patient-teal);
  border-radius: 99px;
  content: "";
  transform: translateX(-50%);
}

.patient-care-menu {
  position: relative;
}

.patient-care-trigger {
  gap: 4px;
  background: transparent;
  border: 0;
  cursor: pointer;
  font: inherit;
  font-weight: inherit;
}

.patient-care-dropdown {
  position: absolute;
  z-index: 120;
  top: calc(100% + 8px);
  left: 50%;
  display: grid;
  min-width: 156px;
  gap: 3px;
  padding: 8px;
  background: var(--patient-paper);
  border: 1px solid var(--patient-line);
  border-radius: 12px;
  box-shadow: var(--shadow-lift);
  transform: translateX(-50%);
}

.patient-care-dropdown::before {
  position: absolute;
  top: -10px;
  right: 0;
  left: 0;
  height: 10px;
  content: "";
}

.patient-care-enter-active,
.patient-care-leave-active {
  transition: opacity 0.14s ease, transform 0.14s ease;
}

.patient-care-enter-from,
.patient-care-leave-to {
  opacity: 0;
  transform: translate(-50%, -5px);
}

.patient-care-link {
  display: flex;
  align-items: center;
  min-height: 42px;
  padding: 0 12px;
  color: var(--ink-secondary);
  border-radius: 9px;
  font-size: 14px;
  text-decoration: none;
  white-space: nowrap;
}

.patient-care-link:hover,
.patient-care-link.is-active {
  color: var(--accent);
  background: var(--bg-accent-soft);
  font-weight: 700;
}

.patient-header-actions {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
  gap: 7px;
}

.patient-selector {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--patient-muted);
  font-size: 12px;
}

.patient-selector select {
  max-width: 150px;
  height: 38px;
  padding: 0 8px;
  color: var(--patient-ink);
  background: #fff;
  border: 1px solid rgba(11, 61, 145, 0.16);
  border-radius: 9px;
  font: inherit;
}

.patient-bell {
  position: relative;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  min-width: 40px;
  min-height: 40px;
  padding: 0 10px;
  color: var(--patient-ink);
  cursor: pointer;
  background: #fff;
  border: 1px solid rgba(11, 61, 145, 0.12);
  border-radius: 999px;
  font: inherit;
  font-size: 13px;
  font-weight: 650;
  transition: color 0.16s ease, border-color 0.16s ease, background-color 0.16s ease;
}

.patient-bell:hover,
.patient-bell:focus-visible,
.patient-bell.is-active {
  color: var(--patient-teal);
  background: var(--patient-teal-wash);
  border-color: var(--patient-teal);
  outline: none;
}

.patient-bell svg {
  width: 19px;
  height: 19px;
  fill: none;
  stroke: currentColor;
  stroke-linecap: round;
  stroke-linejoin: round;
  stroke-width: 1.8;
}

.patient-bell-label {
  line-height: 1;
}

.patient-bell b {
  position: absolute;
  top: -5px;
  right: -5px;
  min-width: 18px;
  padding: 2px 5px;
  color: #fff;
  background: #d94f3d;
  border-radius: 10px;
  font-size: 10px;
}

.patient-shell.is-elder {
  font-size: 125%;
}

.patient-shell.is-elder :deep(.el-button) {
  min-height: 50px;
  padding-inline: 22px;
}

.patient-account {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 5px 9px 5px 5px;
  color: inherit;
  background: var(--patient-paper);
  border: 1px solid var(--patient-line);
  border-radius: 999px;
  transition: border-color 0.18s ease, transform 0.18s ease;
}

.patient-account:hover {
  border-color: var(--patient-teal);
  transform: translateY(-1px);
}

.patient-avatar {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 29px;
  height: 29px;
  color: #fff;
  background: var(--patient-teal);
  border-radius: 50%;
  font-size: 12px;
  font-weight: 700;
}

.patient-account-copy strong {
  max-width: 72px;
  overflow: hidden;
  font-size: 13px;
  font-weight: 650;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.patient-logout {
  min-height: 44px;
  padding: 0 10px;
  color: var(--patient-muted);
  background: transparent;
  border: 0;
  border-radius: 8px;
  font-size: 13px;
}

.patient-logout:hover {
  color: var(--patient-teal);
  background: var(--patient-teal-wash);
}

.patient-menu-button {
  display: none;
  place-content: center;
  gap: 4px;
  width: 44px;
  height: 44px;
  padding: 0;
  background: var(--patient-paper);
  border: 1px solid var(--patient-line);
  border-radius: 12px;
}

.patient-menu-button span {
  display: block;
  width: 17px;
  height: 1.5px;
  background: var(--patient-ink);
  border-radius: 99px;
}

.patient-mobile-nav {
  display: none;
}

.patient-menu-backdrop {
  display: none;
}

.patient-main {
  min-height: calc(100vh - 74px);
  padding: 32px 0 104px;
}

.patient-ai-fab {
  position: fixed;
  z-index: 60;
  right: max(22px, calc((100vw - 1320px) / 2));
  bottom: 24px;
  display: inline-flex;
  align-items: center;
  gap: 9px;
  min-height: 50px;
  padding: 0 17px 0 8px;
  color: #fff;
  text-decoration: none;
  background: #1677ff;
  border: 1px solid rgba(255, 255, 255, 0.22);
  border-radius: 99px;
  box-shadow: 0 10px 28px rgba(13, 70, 64, 0.28);
  font-weight: 750;
  transition: transform 0.16s ease, background-color 0.16s ease;
}

.patient-ai-fab:hover,
.patient-ai-fab:focus-visible {
  color: #fff;
  background: #095e56;
  outline: none;
  transform: translateY(-2px);
}

.patient-ai-fab-mark {
  display: grid;
  width: 34px;
  height: 34px;
  place-items: center;
  color: #1677ff;
  background: #fff;
  border-radius: 50%;
  font-size: 11px;
  font-weight: 850;
  letter-spacing: 0.04em;
}

.patient-shell.is-elder .patient-ai-fab {
  min-height: 58px;
  padding-right: 21px;
  font-size: 1em;
}

.patient-main-inner {
  width: min(100% - 40px, 1280px);
  margin: 0 auto;
}

@media (max-width: 1120px) {
  .patient-brand-copy small,
  .patient-account-copy {
    display: none;
  }

  .patient-nav-link {
    padding-inline: 7px;
    font-size: 13px;
  }
}

@media (max-width: 920px) {
  .patient-header-inner {
    gap: 10px;
    width: min(100% - 28px, 1320px);
    min-height: 66px;
  }

  .patient-logout {
    display: none;
  }

  .patient-nav {
    display: flex;
    flex: 0 0 auto;
    justify-content: flex-start;
  }

  .patient-nav > .patient-nav-link:not(.patient-care-trigger),
  .patient-nav > .patient-profile-link {
    display: none;
  }

  .patient-care-trigger {
    min-height: 42px;
    padding: 0 9px;
  }

  .patient-care-dropdown {
    position: fixed;
    top: 66px;
    left: 50%;
    width: min(260px, calc(100vw - 28px));
    max-height: calc(100vh - 82px);
    overflow-y: auto;
  }

  .patient-header-actions {
    order: 3;
    margin-left: auto;
  }

  .patient-account,
  .patient-selector > span {
    display: none;
  }

  .patient-selector select {
    max-width: 116px;
  }

  .patient-menu-button {
    display: inline-grid;
  }

  .patient-mobile-nav {
    position: absolute;
    z-index: 82;
    top: calc(100% + 8px);
    right: 14px;
    left: 14px;
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 6px;
    padding: 12px;
    background: var(--patient-paper);
    border: 1px solid var(--patient-line);
    border-radius: 18px;
    box-shadow: 0 24px 70px rgba(11, 61, 145, 0.18);
  }

  .patient-mobile-link {
    display: flex;
    align-items: center;
    justify-content: space-between;
    min-height: 48px;
    padding: 0 14px;
    color: var(--patient-muted-strong);
    border-radius: 11px;
    text-decoration: none;
  }

  .patient-mobile-link:hover,
  .patient-mobile-link.is-active {
    color: var(--patient-teal);
    background: var(--patient-teal-wash);
    font-weight: 700;
  }

  .patient-mobile-logout {
    grid-column: 1 / -1;
    min-height: 46px;
    margin-top: 2px;
    color: var(--patient-orange-deep);
    background: var(--patient-orange-wash);
    border: 0;
    border-radius: 11px;
    font-weight: 650;
  }

  .patient-menu-backdrop {
    position: fixed;
    z-index: 75;
    inset: 0;
    display: block;
    background: rgba(17, 37, 34, 0.28);
  }

  .patient-menu-enter-active,
  .patient-menu-leave-active {
    transition: opacity 0.18s ease, transform 0.18s ease;
  }

  .patient-menu-enter-from,
  .patient-menu-leave-to {
    opacity: 0;
    transform: translateY(-8px);
  }

  .patient-main {
    min-height: calc(100vh - 66px);
    padding: 24px 0 92px;
  }

  .patient-ai-fab {
    right: 14px;
    bottom: 18px;
    min-height: 48px;
  }

  .patient-main-inner {
    width: min(100% - 28px, 1280px);
  }
}

@media (max-width: 520px) {
  .patient-brand-copy {
    display: none;
  }

  .patient-account {
    padding-right: 5px;
  }

  .patient-mobile-nav {
    grid-template-columns: 1fr;
  }

  .patient-mobile-logout {
    grid-column: auto;
  }

  .patient-main {
    padding-top: 20px;
  }
}

@media (max-width: 640px) {
  .patient-selector {
    display: none;
  }
}

/* Staff workspace: the existing side navigation remains unchanged */
.layout {
  height: 100vh;
  background: var(--bg-page);
}

.aside {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  background: #f7f9f7;
  border-right: 1px solid var(--line-hairline);
  transition: width 0.2s cubic-bezier(0.22, 1, 0.36, 1);
}

.logo {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  gap: 11px;
  height: 68px;
  padding: 0 18px;
  border-bottom: 1px solid var(--line-hairline);
}

.logo.collapsed {
  justify-content: center;
  padding: 0;
}

.logo-mark {
  flex-shrink: 0;
  width: 36px;
  height: 36px;
}

.logo-text {
  display: flex;
  flex-direction: column;
  line-height: 1.25;
  white-space: nowrap;
}

.logo-text strong {
  color: var(--ink-primary);
  font-size: 15px;
  font-weight: 650;
  letter-spacing: -0.01em;
}

.logo-text span {
  color: var(--ink-muted);
  font-size: 12px;
}

.aside-mobile-close,
.mobile-staff-menu-button,
.staff-menu-backdrop {
  display: none;
}

.menu-scroll {
  flex: 1;
  padding: 14px 10px;
}

.menu {
  background: transparent;
  border-right: none;
}

.menu :deep(.el-menu-item) {
  position: relative;
  height: 44px;
  margin-bottom: 4px;
  color: var(--ink-secondary);
  border-radius: 10px;
  font-size: 13.5px;
  font-weight: 500;
  line-height: 44px;
  transition: background-color 0.16s ease, color 0.16s ease;
}

.menu :deep(.el-menu-item:hover) {
  color: var(--ink-primary);
  background: var(--bg-subtle);
}

.menu :deep(.el-menu-item.is-active) {
  color: var(--accent);
  background: #e1f0ec;
  box-shadow: inset 0 0 0 1px rgba(15, 118, 110, 0.08);
  font-weight: 650;
}

.menu :deep(.el-sub-menu__title) {
  height: 44px;
  margin-bottom: 4px;
  color: var(--ink-secondary);
  border-radius: 10px;
  font-size: 13.5px;
  font-weight: 600;
  line-height: 44px;
}

.menu :deep(.el-sub-menu__title:hover) {
  color: var(--ink-primary);
  background: var(--bg-subtle);
}

.menu :deep(.el-sub-menu.is-active > .el-sub-menu__title) {
  color: var(--accent);
  background: #edf5f3;
  font-weight: 700;
}

.menu :deep(.el-sub-menu .el-menu-item) {
  min-width: 0;
  padding-left: 42px !important;
  font-size: 13px;
}

.menu-icon {
  display: inline-grid;
  flex: 0 0 auto;
  width: 20px;
  height: 20px;
  margin-right: 10px;
  color: var(--ink-muted);
  place-items: center;
  transition: color 0.16s ease;
}

.menu-icon svg {
  width: 19px;
  height: 19px;
  fill: none;
  stroke: currentColor;
  stroke-linecap: round;
  stroke-linejoin: round;
  stroke-width: 1.65;
}

.menu :deep(.el-menu-item:hover) .menu-icon {
  color: var(--ink-secondary);
}

.menu :deep(.el-menu-item.is-active) .menu-icon {
  color: var(--accent);
}

.menu-badge {
  position: absolute;
  top: 11px;
  right: 12px;
  min-width: 24px;
  height: 22px;
  margin-left: 0;
  padding: 0 6px;
  color: #fff;
  background: var(--patient-orange);
  border-radius: 999px;
  font-size: 11px;
  font-variant-numeric: tabular-nums;
  font-weight: 750;
  line-height: 22px;
  text-align: center;
}

.menu.el-menu--collapse .menu-badge {
  position: absolute;
  top: 5px;
  right: 5px;
  width: 8px;
  min-width: 8px;
  height: 8px;
  padding: 0;
  overflow: hidden;
  font-size: 0;
  line-height: 8px;
}

.aside-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin: 10px;
  padding: 12px 13px;
  background: #edf3f0;
  border-top: 1px solid var(--line-hairline);
  border-radius: 11px;
  font-size: 12px;
}

.foot-role {
  color: var(--accent);
  font-weight: 600;
}

.foot-user {
  overflow: hidden;
  color: var(--ink-muted);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.shell-right {
  min-width: 0;
}

.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 68px;
  padding: 0 24px;
  background: var(--bg-surface);
  border-bottom: 1px solid var(--line-hairline);
}

.header-left,
.header-right {
  display: flex;
  align-items: center;
  gap: 14px;
}

.collapse-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 40px;
  padding: 0;
  color: var(--ink-secondary);
  background: var(--bg-surface);
  border: 1px solid var(--line-hairline);
  border-radius: 8px;
  cursor: pointer;
  transition: border-color 0.16s ease, color 0.16s ease, background-color 0.16s ease;
}

.collapse-btn:hover {
  color: var(--ink-primary);
  background: var(--bg-subtle);
  border-color: var(--line-strong);
}

.title-group {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.page-kicker {
  color: var(--ink-muted);
  font-size: 12px;
  font-weight: 650;
  letter-spacing: 0.04em;
}

.page-title {
  margin: 0;
  color: var(--ink-primary);
  font-size: 19px;
  font-weight: 650;
  letter-spacing: -0.015em;
}

.user-pill {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 5px 11px 5px 7px;
  background: #f7f9fc;
  border: 1px solid var(--line-hairline);
  border-radius: 999px;
}

.role-badge {
  padding: 2px 8px;
  color: var(--accent);
  background: var(--bg-accent-soft);
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
}

.user-name {
  color: var(--ink-primary);
  font-size: 13px;
  font-weight: 500;
}

.logout-btn {
  color: var(--ink-secondary);
  font-size: 13px;
}

.logout-btn:hover {
  color: var(--accent);
}

.main {
  padding: 24px 28px 32px;
  overflow-y: auto;
  background: var(--bg-page);
}

.main-inner {
  max-width: 1480px;
  margin: 0 auto;
}

@media (max-width: 768px) {
  .aside {
    position: fixed;
    z-index: 100;
    top: 0;
    bottom: 0;
    left: 0;
    width: 228px !important;
    box-shadow: 18px 0 48px rgba(18, 43, 39, 0.18);
    transform: translateX(-105%);
    transition: transform 0.22s cubic-bezier(0.22, 1, 0.36, 1);
  }

  .aside.is-mobile-open {
    transform: translateX(0);
  }

  .aside-mobile-close {
    display: inline-grid;
    width: 44px;
    height: 44px;
    margin-left: auto;
    padding: 0;
    color: var(--ink-secondary);
    background: transparent;
    border: 0;
    border-radius: 9px;
    cursor: pointer;
    place-items: center;
  }

  .aside-mobile-close svg,
  .mobile-staff-menu-button svg {
    width: 19px;
    height: 19px;
    fill: none;
    stroke: currentColor;
    stroke-linecap: round;
    stroke-width: 1.7;
  }

  .staff-menu-backdrop {
    position: fixed;
    z-index: 95;
    inset: 0;
    display: block;
    background: rgba(17, 37, 34, 0.34);
  }

  .mobile-staff-menu-button {
    display: inline-grid;
    width: 44px;
    height: 44px;
    padding: 0;
    color: var(--ink-secondary);
    background: #f7f9fc;
    border: 1px solid var(--line-hairline);
    border-radius: 9px;
    cursor: pointer;
    place-items: center;
  }

  .header {
    padding: 0 14px;
  }

  .collapse-btn {
    display: none;
  }

  .page-kicker {
    display: none;
  }

  .main {
    padding: 14px;
  }

  .user-pill {
    display: none;
  }
}
</style>
