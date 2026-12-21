<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '../store/user'
import clinicEmblem from '../assets/images/clinic-emblem.svg'
import { publicText } from '../views/portal/portalRules'

const props = defineProps({
  hospital: { type: Object, default: null }
})

const route = useRoute()
const router = useRouter()
const store = useUserStore()
const mobileNavOpen = ref(false)
const elderMode = ref(localStorage.getItem('clinic_elder_mode') === '1')

const navItems = [
  { label: '首页', to: '/' },
  { label: '科室', to: '/portal/departments' },
  { label: '医生团队', to: '/portal/doctors' },
  { label: '健康科普', to: '/portal/articles' },
  { label: '就诊须知', to: '/#visit-guide' }
]

const hospitalName = computed(() => props.hospital?.hospitalName || '社区医院')
const hospitalAddress = computed(() => publicText(props.hospital?.address))
const hospitalPhone = computed(() => publicText(props.hospital?.phone))
const hospitalHours = computed(() => publicText(props.hospital?.serviceHours))
const displayUserName = computed(() => store.displayName || '已登录用户')

function isNavActive(item) {
  if (item.to === '/') {
    return route.path === '/' && route.hash !== '#visit-guide'
  }
  if (item.to === '/#visit-guide') {
    return route.path === '/' && route.hash === '#visit-guide'
  }
  return route.path === item.to
}

function handleNavClick(item) {
  mobileNavOpen.value = false
  if (item.to === '/#visit-guide' && route.path === '/') {
    const target = document.getElementById('visit-guide')
    if (target) {
      target.scrollIntoView({ behavior: 'smooth', block: 'start' })
    }
  }
}

function handleUserCommand(command) {
  mobileNavOpen.value = false
  if (command === 'enter') {
    router.push(store.homePath)
  } else if (command === 'logout') {
    store.reset()
    router.replace('/')
  }
}

function enterSystem() {
  mobileNavOpen.value = false
  router.push(store.homePath)
}

function logout() {
  store.reset()
  mobileNavOpen.value = false
  router.replace('/')
}

function closeDrawer() {
  mobileNavOpen.value = false
}

function onKeydown(event) {
  if (event.key === 'Escape' && mobileNavOpen.value) {
    mobileNavOpen.value = false
  }
}

function syncElderMode() {
  elderMode.value = localStorage.getItem('clinic_elder_mode') === '1'
}

watch(mobileNavOpen, (open) => {
  document.body.style.overflow = open ? 'hidden' : ''
})

watch(() => route.fullPath, () => {
  mobileNavOpen.value = false
})

onMounted(() => {
  window.addEventListener('clinic-elder-change', syncElderMode)
  window.addEventListener('keydown', onKeydown)
})

onBeforeUnmount(() => {
  document.body.style.overflow = ''
  window.removeEventListener('clinic-elder-change', syncElderMode)
  window.removeEventListener('keydown', onKeydown)
})
</script>

<template>
  <div id="top" class="portal-shell" :class="{ 'is-elder': elderMode }">
    <a class="skip-link" href="#portal-main">跳到主要内容</a>

    <header class="portal-header">
      <div class="header-inner">
        <router-link class="portal-brand" to="/" aria-label="返回门户首页" @click="closeDrawer">
          <img :src="clinicEmblem" alt="" width="38" height="38" />
          <span class="brand-text">
            <strong>{{ hospitalName }}</strong>
            <small>社区门诊与健康服务</small>
          </span>
        </router-link>

        <nav class="portal-nav" aria-label="门户导航">
          <router-link
            v-for="item in navItems"
            :key="item.to"
            :to="item.to"
            :class="{ active: isNavActive(item) }"
            @click="handleNavClick(item)"
          >
            {{ item.label }}
          </router-link>
        </nav>

        <div class="header-actions">
          <template v-if="store.token">
            <el-dropdown trigger="click" @command="handleUserCommand">
              <button type="button" class="user-trigger">
                <span class="user-avatar" aria-hidden="true">{{ displayUserName.slice(0, 1) }}</span>
                <span class="user-label">{{ displayUserName }}</span>
                <svg class="chevron" viewBox="0 0 24 24" aria-hidden="true">
                  <path d="m6 9 6 6 6-6" />
                </svg>
              </button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="enter">进入系统</el-dropdown-item>
                  <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
          <template v-else>
            <router-link class="header-btn outline" to="/login">登录</router-link>
            <router-link class="header-btn solid" to="/register">注册</router-link>
          </template>
        </div>

        <button
          type="button"
          class="menu-toggle"
          :aria-expanded="mobileNavOpen"
          aria-controls="portal-mobile-drawer"
          aria-label="展开或收起导航菜单"
          @click="mobileNavOpen = !mobileNavOpen"
        >
          <svg viewBox="0 0 24 24" aria-hidden="true">
            <path v-if="!mobileNavOpen" d="M4 7h16M4 12h16M4 17h16" />
            <path v-else d="m6 6 12 12M18 6 6 18" />
          </svg>
        </button>
      </div>
    </header>

    <transition name="drawer-fade">
      <div
        v-if="mobileNavOpen"
        id="portal-mobile-drawer"
        class="mobile-drawer"
        role="dialog"
        aria-modal="true"
        aria-label="门户导航菜单"
      >
        <div class="drawer-head">
          <router-link class="portal-brand" to="/" @click="closeDrawer">
            <img :src="clinicEmblem" alt="" width="36" height="36" />
            <span class="brand-text">
              <strong>{{ hospitalName }}</strong>
            </span>
          </router-link>
          <button
            type="button"
            class="menu-toggle"
            aria-label="关闭导航菜单"
            @click="closeDrawer"
          >
            <svg viewBox="0 0 24 24" aria-hidden="true">
              <path d="m6 6 12 12M18 6 6 18" />
            </svg>
          </button>
        </div>

        <nav class="drawer-nav" aria-label="移动端导航">
          <router-link
            v-for="item in navItems"
            :key="item.to"
            :to="item.to"
            :class="{ active: isNavActive(item) }"
            @click="handleNavClick(item)"
          >
            <span>{{ item.label }}</span>
            <span aria-hidden="true">→</span>
          </router-link>
        </nav>

        <div class="drawer-actions">
          <template v-if="store.token">
            <div class="drawer-user">当前登录：<strong>{{ displayUserName }}</strong></div>
            <button type="button" class="header-btn solid block" @click="enterSystem">进入系统</button>
            <button type="button" class="header-btn outline block" @click="logout">退出登录</button>
          </template>
          <template v-else>
            <router-link class="header-btn solid block" to="/register" @click="closeDrawer">注册</router-link>
            <router-link class="header-btn outline block" to="/login" @click="closeDrawer">登录</router-link>
          </template>
        </div>
      </div>
    </transition>

    <main id="portal-main" class="portal-main">
      <slot />
    </main>

    <footer class="portal-footer">
      <div class="footer-inner">
        <div class="footer-grid">
          <div class="footer-brand-col">
            <div class="footer-brand">
              <img :src="clinicEmblem" alt="" width="34" height="34" />
              <strong>{{ hospitalName }}</strong>
            </div>
            <p>地址：{{ hospitalAddress }}</p>
            <p>电话：{{ hospitalPhone }}</p>
            <p>门诊时间：{{ hospitalHours }}</p>
          </div>

          <div class="footer-links-col">
            <h3>快速链接</h3>
            <ul>
              <li><router-link to="/portal/departments">临床科室</router-link></li>
              <li><router-link to="/portal/doctors">医生团队</router-link></li>
              <li><router-link to="/portal/articles">健康科普</router-link></li>
              <li><router-link to="/login">患者/医护登录</router-link></li>
            </ul>
          </div>
        </div>

        <div class="footer-bottom">
          <span>© {{ new Date().getFullYear() }} {{ hospitalName }} 版权所有</span>
          <span>备案号：待填写</span>
        </div>
      </div>
    </footer>
  </div>
</template>

<style scoped>
.portal-shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  color: var(--ink-primary);
  background: var(--bg-page);
  overflow-x: clip;
}

.portal-shell.is-elder {
  font-size: 120%;
}

.portal-shell.is-elder :deep(.el-button),
.portal-shell.is-elder .header-btn,
.portal-shell.is-elder .portal-nav a,
.portal-shell.is-elder .user-trigger {
  min-height: 48px;
}

.skip-link {
  position: fixed;
  top: 8px;
  left: 8px;
  z-index: 120;
  padding: 10px 14px;
  color: #fff;
  background: var(--accent);
  border-radius: var(--radius-control);
  text-decoration: none;
  transform: translateY(-160%);
}

.skip-link:focus {
  transform: translateY(0);
}

.portal-header {
  position: sticky;
  top: 0;
  z-index: 50;
  background: rgba(255, 255, 255, 0.9);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
  border-bottom: 1px solid var(--line);
}

.header-inner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  width: min(1200px, calc(100% - 40px));
  min-height: 68px;
  margin: 0 auto;
}

.portal-brand {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
  gap: 10px;
  color: inherit;
  text-decoration: none;
  min-height: 44px;
}

.portal-brand img {
  width: 38px;
  height: 38px;
  flex: 0 0 auto;
}

.brand-text {
  display: flex;
  flex-direction: column;
  line-height: 1.25;
}

.brand-text strong {
  max-width: 220px;
  overflow: hidden;
  font-size: 16px;
  font-weight: 700;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--ink-primary);
}

.brand-text small {
  margin-top: 2px;
  color: var(--ink-secondary);
  font-size: 12px;
}

.portal-nav {
  display: flex;
  align-items: center;
  gap: 4px;
}

.portal-nav a {
  display: inline-flex;
  align-items: center;
  min-height: 44px;
  padding: 0 14px;
  color: var(--ink-secondary);
  border-radius: var(--radius-control);
  font-size: 14px;
  font-weight: 600;
  text-decoration: none;
  white-space: nowrap;
  transition: color 0.18s ease, background-color 0.18s ease;
}

.portal-nav a:hover,
.portal-nav a:focus-visible,
.portal-nav a.active {
  color: var(--accent);
  background: var(--accent-soft);
}

.header-actions {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
  gap: 10px;
}

.header-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 44px;
  padding: 0 18px;
  border-radius: var(--radius-control);
  font: inherit;
  font-size: 14px;
  font-weight: 600;
  text-decoration: none;
  cursor: pointer;
  white-space: nowrap;
  transition: background-color 0.18s ease, border-color 0.18s ease, color 0.18s ease;
}

.header-btn.outline {
  color: var(--accent);
  background: #fff;
  border: 1px solid var(--accent);
}

.header-btn.outline:hover,
.header-btn.outline:focus-visible {
  background: var(--accent-soft);
}

.header-btn.solid {
  color: #fff;
  background: var(--accent);
  border: 1px solid var(--accent);
}

.header-btn.solid:hover,
.header-btn.solid:focus-visible {
  background: var(--accent-hover);
  border-color: var(--accent-hover);
}

.header-btn.block {
  width: 100%;
}

.user-trigger {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  min-height: 44px;
  padding: 4px 12px 4px 6px;
  color: var(--ink-primary);
  background: #fff;
  border: 1px solid var(--line-strong);
  border-radius: 999px;
  cursor: pointer;
  font: inherit;
  font-size: 14px;
  font-weight: 600;
  transition: border-color 0.18s ease, background-color 0.18s ease;
}

.user-trigger:hover,
.user-trigger:focus-visible {
  border-color: var(--accent);
  background: var(--bg-subtle);
}

.user-avatar {
  display: grid;
  place-items: center;
  width: 30px;
  height: 30px;
  color: #fff;
  background: var(--accent);
  border-radius: 50%;
  font-size: 13px;
  font-weight: 700;
}

.user-label {
  max-width: 110px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.chevron {
  width: 16px;
  height: 16px;
  fill: none;
  stroke: var(--ink-secondary);
  stroke-width: 2;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.menu-toggle {
  display: none;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  padding: 0;
  color: var(--ink-primary);
  background: #fff;
  border: 1px solid var(--line-strong);
  border-radius: var(--radius-control);
  cursor: pointer;
}

.menu-toggle svg {
  width: 22px;
  height: 22px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.9;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.mobile-drawer {
  position: fixed;
  inset: 0;
  z-index: 100;
  display: flex;
  flex-direction: column;
  padding: 16px 20px 28px;
  background: #fff;
  overflow-y: auto;
}

.drawer-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 16px;
  border-bottom: 1px solid var(--line);
}

.drawer-nav {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-top: 20px;
}

.drawer-nav a {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: 52px;
  padding: 0 16px;
  color: var(--ink-primary);
  border-radius: var(--radius-card);
  font-size: 16px;
  font-weight: 600;
  text-decoration: none;
}

.drawer-nav a.active,
.drawer-nav a:hover {
  color: var(--accent);
  background: var(--accent-soft);
}

.drawer-actions {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-top: auto;
  padding-top: 24px;
  border-top: 1px solid var(--line);
}

.drawer-user {
  color: var(--ink-secondary);
  font-size: 14px;
  margin-bottom: 4px;
}

.drawer-user strong {
  color: var(--ink-primary);
}

.drawer-fade-enter-active,
.drawer-fade-leave-active {
  transition: opacity 0.2s ease;
}

.drawer-fade-enter-from,
.drawer-fade-leave-to {
  opacity: 0;
}

.portal-main {
  flex: 1;
}

.portal-footer {
  margin-top: 56px;
  background: #fff;
  border-top: 1px solid var(--line);
}

.footer-inner {
  width: min(1200px, calc(100% - 40px));
  margin: 0 auto;
  padding: 36px 0 24px;
}

.footer-grid {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 32px;
}

.footer-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}

.footer-brand strong {
  font-size: 16px;
  color: var(--ink-primary);
}

.footer-brand-col p {
  margin: 6px 0 0;
  color: var(--ink-secondary);
  font-size: 13px;
  line-height: 1.6;
}

.footer-links-col h3 {
  margin: 0 0 10px;
  color: var(--ink-primary);
  font-size: 14px;
  font-weight: 700;
}

.footer-links-col ul {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 20px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.footer-links-col a {
  display: inline-flex;
  align-items: center;
  min-height: 44px;
  color: var(--ink-secondary);
  font-size: 13px;
  text-decoration: none;
}

.footer-links-col a:hover {
  color: var(--accent);
}

.footer-bottom {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 8px 20px;
  margin-top: 24px;
  padding-top: 18px;
  color: var(--ink-muted);
  border-top: 1px solid var(--line);
  font-size: 12px;
}

@media (max-width: 1199px) {
  .brand-text small {
    display: none;
  }
}

@media (max-width: 767px) {
  .header-inner,
  .footer-inner {
    width: calc(100% - 32px);
  }

  .header-inner {
    min-height: 62px;
    gap: 10px;
  }

  .portal-brand strong {
    max-width: 170px;
    font-size: 15px;
  }

  .portal-nav,
  .header-actions {
    display: none;
  }

  .menu-toggle {
    display: inline-flex;
  }

  .portal-footer {
    margin-top: 40px;
  }

  .footer-grid {
    flex-direction: column;
    gap: 20px;
  }

  .footer-bottom {
    flex-direction: column;
    gap: 4px;
  }
}
</style>
