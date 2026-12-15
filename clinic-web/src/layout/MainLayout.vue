<script setup>
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '../store/user'
import clinicEmblem from '../assets/images/clinic-emblem.svg'

const store = useUserStore()
const route = useRoute()
const router = useRouter()
const collapsed = ref(false)
const patientMenuOpen = ref(false)
const staffMenuOpen = ref(false)
const patientMenuButton = ref()
const patientMenu = ref()
const staffMenuButton = ref()
const staffMenuClose = ref()

const patientNavigation = [
  { label: '首页', path: '/patient/home' },
  { label: '医院信息', path: '/patient/hospital' },
  { label: '在线挂号', path: '/patient/booking' },
  { label: '我的挂号', path: '/patient/appointments' },
  { label: '缴费取药', path: '/patient/prescriptions' },
  { label: '医生处方单', path: '/patient/slips' },
  { label: '个人中心', path: '/patient/profile' }
]

const currentTitle = computed(() => route.meta.title || '工作台')
const patientInitial = computed(() => store.displayName?.trim().slice(0, 1) || '患')

function logout() {
  store.reset()
  router.replace('/login')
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
    staffMenuOpen.value = false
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
})
</script>

<template>
  <div v-if="store.isPatient" class="patient-shell">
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
        </nav>

        <div class="patient-header-actions">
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
            @click="patientMenuOpen ? closePatientMenu() : (patientMenuOpen = true)"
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
            v-for="item in patientNavigation"
            :key="item.path"
            :to="item.path"
            class="patient-mobile-link"
            :class="{ 'is-active': route.path === item.path }"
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

    <main class="patient-main">
      <div class="patient-main-inner">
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
          :default-active="route.path"
          :collapse="collapsed"
          :collapse-transition="false"
          router
          class="menu"
          @select="staffMenuOpen = false"
        >
          <el-menu-item v-for="menu in store.menus" :key="menu.path" :index="menu.path">
            <span class="menu-dot" />
            <template #title>{{ menu.title }}</template>
          </el-menu-item>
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
  border-bottom: 1px solid rgba(18, 53, 49, 0.1);
  background: rgba(255, 253, 248, 0.96);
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
  font-family: var(--patient-font-display);
  font-size: 15px;
  font-weight: 700;
  letter-spacing: -0.02em;
}

.patient-brand-copy small,
.patient-account-copy small {
  margin-top: 3px;
  color: var(--patient-muted);
  font-size: 10.5px;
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
  min-height: 42px;
  padding: 0 10px;
  color: var(--patient-muted-strong);
  border-radius: 10px;
  font-size: 13px;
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
  background: var(--patient-orange);
  border-radius: 99px;
  content: "";
  transform: translateX(-50%);
}

.patient-header-actions {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
  gap: 7px;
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
  font-size: 12px;
  font-weight: 650;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.patient-logout {
  min-height: 38px;
  padding: 0 8px;
  color: var(--patient-muted);
  background: transparent;
  border: 0;
  border-radius: 8px;
  font-size: 12px;
}

.patient-logout:hover {
  color: var(--patient-orange-deep);
  background: var(--patient-orange-wash);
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
  padding: 32px 0 56px;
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
    font-size: 12px;
  }
}

@media (max-width: 920px) {
  .patient-header-inner {
    width: min(100% - 28px, 1320px);
    min-height: 66px;
  }

  .patient-nav,
  .patient-logout {
    display: none;
  }

  .patient-header-actions {
    margin-left: auto;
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
    box-shadow: 0 24px 70px rgba(17, 49, 45, 0.18);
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
    padding: 24px 0 44px;
  }

  .patient-main-inner {
    width: min(100% - 28px, 1280px);
  }
}

@media (max-width: 520px) {
  .patient-brand-copy strong {
    font-size: 14px;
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
  font-family: "Noto Serif SC", "Songti SC", "STSong", serif;
  font-size: 15px;
  font-weight: 650;
  letter-spacing: -0.01em;
}

.logo-text span {
  color: var(--ink-muted);
  font-size: 11.5px;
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

.menu-dot {
  width: 6px;
  height: 6px;
  margin-right: 10px;
  background: currentColor;
  border-radius: 50%;
  opacity: 0.45;
}

.menu :deep(.el-menu-item.is-active) .menu-dot {
  opacity: 1;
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
  width: 34px;
  height: 34px;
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
  font-size: 11px;
  font-weight: 650;
  letter-spacing: 0.04em;
}

.page-title {
  margin: 0;
  color: var(--ink-primary);
  font-family: "Noto Serif SC", "Songti SC", "STSong", serif;
  font-size: 19px;
  font-weight: 650;
  letter-spacing: -0.015em;
}

.user-pill {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 5px 11px 5px 7px;
  background: #f5f8f6;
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
    width: 38px;
    height: 38px;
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
    width: 40px;
    height: 40px;
    padding: 0;
    color: var(--ink-secondary);
    background: #f5f8f6;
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
