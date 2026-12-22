import { createRouter, createWebHistory } from 'vue-router'
import MainLayout from '../layout/MainLayout.vue'
import { clearPendingRestore, markPendingRestore } from '../utils/portalScroll'
import { registerPageErrorNavigator, navigateToPageError } from '../utils/pageError'
import { createApiError } from '../utils/apiError'
import ErrorPage from '../views/error/ErrorPage.vue'

if (typeof window !== 'undefined' && 'scrollRestoration' in window.history) {
  // 交由 Vue Router scrollBehavior 与异步恢复工具统一管理，避免刷新/后退原生抢跳
  window.history.scrollRestoration = 'manual'
}

const viewMap = {
  '/dashboard': () => import('../views/dashboard/index.vue'),
  '/dashboard/details/:cardKey': () => import('../views/dashboard/details.vue'),
  '/registration': () => import('../views/registration/index.vue'),
  '/schedule': () => import('../views/schedule/index.vue'),
  '/clinic/queue': () => import('../views/clinic/queue.vue'),
  '/exam/workbench': () => import('../views/exam/workbench.vue'),
  '/pharmacy/dispense': () => import('../views/pharmacy/dispense.vue'),
  '/pharmacy/stock': () => import('../views/pharmacy/stock.vue'),
  '/charge': () => import('../views/charge/index.vue'),
  '/report': () => import('../views/report/index.vue'),
  '/audit': () => import('../views/audit/index.vue'),
  '/hospital': () => import('../views/hospital/index.vue'),
  '/patient/home': () => import('../views/patient/home.vue'),
  '/patient/booking': () => import('../views/patient/booking.vue'),
  '/patient/appointments': () => import('../views/patient/appointments.vue'),
  '/patient/slips': () => import('../views/patient/slips.vue'),
  '/patient/prescriptions': () => import('../views/patient/prescriptions.vue'),
  '/patient/exams': () => import('../views/patient/exams.vue'),
  '/patient/records': () => import('../views/patient/records.vue'),
  '/patient/records/:recordId': () => import('../views/patient/record-detail.vue'),
  '/clinic/patients/:patientId/records': () => import('../views/clinic/patient-records.vue'),
  '/clinic/records/:recordId': () => import('../views/clinic/record-detail.vue'),
  '/patient/hospital': () => import('../views/patient/hospital.vue'),
  '/patient/profile': () => import('../views/patient/profile.vue'),
  '/patient/family': () => import('../views/patient/family.vue'),
  '/patient/card': () => import('../views/patient/card.vue'),
  '/patient/notifications': () => import('../views/patient/notifications.vue'),
  '/patient/invoice/:chargeId': () => import('../views/patient/invoice.vue'),
  '/patient/triage': () => import('../views/patient/health.vue'),
  '/patient/self-exam': () => import('../views/patient/health.vue'),
  '/patient/consultation': () => import('../views/patient/health.vue'),
  '/patient/archive': () => import('../views/patient/health.vue'),
  '/patient/article/:id': () => import('../views/patient/article.vue'),
  '/patient/ai': () => import('../views/patient/ai.vue'),
  '/doctor/care': () => import('../views/clinic/care-assistant.vue'),
  '/basic/department': () => import('../views/basic/department.vue'),
  '/basic/employee': () => import('../views/basic/employee.vue'),
  '/basic/medicine': () => import('../views/basic/medicine.vue'),
  '/basic/patient': () => import('../views/basic/patient.vue'),
  '/system': () => import('../views/system/index.vue')
}

const routeMetaMap = {
  '/dashboard/details/:cardKey': { parent: '/dashboard', backLabel: '返回工作台' },
  '/registration': { parent: '/dashboard', backLabel: '返回工作台' },
  '/schedule': { parent: '/dashboard', backLabel: '返回工作台' },
  '/clinic/queue': { parent: '/dashboard', backLabel: '返回工作台' },
  '/clinic/visit/:regId': { parent: '/clinic/queue', backLabel: '返回医生队列' },
  '/clinic/patients/:patientId/records': { parent: '/clinic/queue', backLabel: '返回医生队列' },
  '/clinic/records/:recordId': { parent: '/clinic/queue', backLabel: '返回病历列表', restoreQuery: true },
  '/exam/workbench': { parent: '/dashboard', backLabel: '返回工作台' },
  '/pharmacy/dispense': { parent: '/dashboard', backLabel: '返回工作台' },
  '/pharmacy/stock': { parent: '/dashboard', backLabel: '返回工作台' },
  '/charge': { parent: '/dashboard', backLabel: '返回工作台' },
  '/report': { parent: '/dashboard', backLabel: '返回工作台' },
  '/audit': { parent: '/dashboard', backLabel: '返回工作台' },
  '/hospital': { parent: '/dashboard', backLabel: '返回工作台' },
  '/doctor/care': { parent: '/dashboard', backLabel: '返回工作台' },
  '/basic/department': { parent: '/dashboard', backLabel: '返回工作台' },
  '/basic/employee': { parent: '/dashboard', backLabel: '返回工作台' },
  '/basic/medicine': { parent: '/dashboard', backLabel: '返回工作台' },
  '/basic/patient': { parent: '/dashboard', backLabel: '返回工作台' },
  '/system': { parent: '/dashboard', backLabel: '返回工作台' },
  '/patient/booking': { parent: '/patient/home', backLabel: '返回患者首页' },
  '/patient/appointments': { parent: '/patient/home', backLabel: '返回患者首页' },
  '/patient/slips': { parent: '/patient/home', backLabel: '返回患者首页' },
  '/patient/prescriptions': { parent: '/patient/home', backLabel: '返回患者首页' },
  '/patient/exams': { parent: '/patient/home', backLabel: '返回患者首页' },
  '/patient/records': { parent: '/patient/home', backLabel: '返回患者首页' },
  '/patient/records/:recordId': { parent: '/patient/records', backLabel: '返回病历列表', restoreQuery: true },
  '/patient/hospital': { parent: '/patient/home', backLabel: '返回患者首页' },
  '/patient/profile': { parent: '/patient/home', backLabel: '返回患者首页' },
  '/patient/family': { parent: '/patient/profile', backLabel: '返回个人中心' },
  '/patient/card': { parent: '/patient/profile', backLabel: '返回个人中心' },
  '/patient/notifications': { parent: '/patient/home', backLabel: '返回患者首页' },
  '/patient/invoice/:chargeId': { parent: '/patient/prescriptions', backLabel: '返回缴费记录' },
  '/patient/triage': { parent: '/patient/home', backLabel: '返回患者首页' },
  '/patient/self-exam': { parent: '/patient/home', backLabel: '返回患者首页' },
  '/patient/consultation': { parent: '/patient/home', backLabel: '返回患者首页' },
  '/patient/archive': { parent: '/patient/home', backLabel: '返回患者首页' },
  '/patient/article/:id': { parent: '/patient/hospital', backLabel: '返回科普列表' },
  '/patient/ai': { parent: '/patient/home', backLabel: '返回患者首页' }
}

const router = createRouter({
  history: createWebHistory(),
  scrollBehavior(to, from, savedPosition) {
    if (savedPosition) {
      if (to.meta?.publicPortal) {
        markPendingRestore(to.fullPath, savedPosition)
        return false
      }
      clearPendingRestore()
      return savedPosition
    }
    clearPendingRestore()
    if (to.hash) {
      return { el: to.hash, top: 84, behavior: 'smooth' }
    }
    return { top: 0, left: 0 }
  },
  routes: [
    {
      path: '/',
      name: 'Portal',
      component: () => import('../views/portal/index.vue'),
      meta: { title: '医院门户', publicPortal: true }
    },
    {
      path: '/login',
      name: 'Login',
      component: () => import('../views/login/index.vue')
    },
    {
      path: '/register',
      name: 'Register',
      component: () => import('../views/register/index.vue')
    },
    {
      path: '/portal/departments',
      name: 'PortalDepartments',
      component: () => import('../views/portal/departments.vue'),
      meta: { title: '临床科室', publicPortal: true }
    },
    {
      path: '/portal/doctors',
      name: 'PortalDoctors',
      component: () => import('../views/portal/doctors.vue'),
      meta: { title: '医生团队', publicPortal: true }
    },
    {
      path: '/portal/articles',
      name: 'PortalArticles',
      component: () => import('../views/portal/articles.vue'),
      meta: { title: '健康科普', publicPortal: true }
    },
    {
      path: '/articles/:id',
      name: 'PublicArticle',
      component: () => import('../views/portal/article.vue'),
      meta: { title: '健康科普', publicPortal: true }
    },
    {
      path: '/',
      name: 'Main',
      component: MainLayout,
      children: [
        {
          path: 'dashboard',
          name: 'Dashboard',
          component: () => import('../views/dashboard/index.vue'),
          meta: { title: '工作台' }
        },
        {
          path: 'dashboard/details/:cardKey',
          name: 'DashboardDetails',
          component: viewMap['/dashboard/details/:cardKey'],
          meta: { title: '工作台明细', ...routeMetaMap['/dashboard/details/:cardKey'] }
        },
        {
          path: 'schedule',
          name: 'menu:/schedule',
          component: () => import('../views/schedule/index.vue'),
          meta: { title: '排班号源', ...routeMetaMap['/schedule'] }
        },
        {
          path: 'clinic/visit/:regId',
          name: 'ClinicVisit',
          component: () => import('../views/clinic/visit.vue'),
          meta: { title: '接诊详情', ...routeMetaMap['/clinic/visit/:regId'] }
        },
        {
          path: 'clinic/patients/:patientId/records',
          name: 'ClinicPatientRecords',
          component: viewMap['/clinic/patients/:patientId/records'],
          meta: { title: '患者历次病历', ...routeMetaMap['/clinic/patients/:patientId/records'] }
        },
        {
          path: 'clinic/records/:recordId',
          name: 'ClinicRecordDetail',
          component: viewMap['/clinic/records/:recordId'],
          meta: { title: '病历详情', ...routeMetaMap['/clinic/records/:recordId'] }
        },
        {
          path: 'basic/patient',
          name: 'menu:/basic/patient',
          component: viewMap['/basic/patient'],
          meta: { title: '患者档案', ...routeMetaMap['/basic/patient'] }
        },
        {
          path: 'patient/home',
          name: 'menu:/patient/home',
          component: () => import('../views/patient/home.vue'),
          meta: { title: '患者首页' }
        },
        {
          path: 'patient/booking',
          name: 'menu:/patient/booking',
          component: () => import('../views/patient/booking.vue'),
          meta: { title: '在线挂号', ...routeMetaMap['/patient/booking'] }
        },
        {
          path: 'patient/appointments',
          name: 'menu:/patient/appointments',
          component: () => import('../views/patient/appointments.vue'),
          meta: { title: '我的挂号', ...routeMetaMap['/patient/appointments'] }
        },
        {
          path: 'patient/slips',
          name: 'menu:/patient/slips',
          component: () => import('../views/patient/slips.vue'),
          meta: { title: '医生处方单', ...routeMetaMap['/patient/slips'] }
        },
        {
          path: 'patient/prescriptions',
          name: 'menu:/patient/prescriptions',
          component: () => import('../views/patient/prescriptions.vue'),
          meta: { title: '缴费取药', ...routeMetaMap['/patient/prescriptions'] }
        },
        {
          path: 'patient/hospital',
          name: 'menu:/patient/hospital',
          component: () => import('../views/patient/hospital.vue'),
          meta: { title: '医院信息', ...routeMetaMap['/patient/hospital'] }
        },
        {
          path: 'patient/profile',
          name: 'menu:/patient/profile',
          component: () => import('../views/patient/profile.vue'),
          meta: { title: '个人中心', ...routeMetaMap['/patient/profile'] }
        },
        {
          path: 'patient/exams',
          name: 'menu:/patient/exams',
          component: viewMap['/patient/exams'],
          meta: { title: '检查报告', ...routeMetaMap['/patient/exams'] }
        },
        {
          path: 'patient/records',
          name: 'menu:/patient/records',
          component: viewMap['/patient/records'],
          meta: { title: '我的病历', ...routeMetaMap['/patient/records'] }
        },
        {
          path: 'patient/records/:recordId',
          name: 'PatientRecordDetail',
          component: viewMap['/patient/records/:recordId'],
          meta: { title: '病历详情', ...routeMetaMap['/patient/records/:recordId'] }
        },
        {
          path: 'patient/family',
          name: 'PatientFamily',
          component: viewMap['/patient/family'],
          meta: { title: '就诊人管理', ...routeMetaMap['/patient/family'] }
        },
        {
          path: 'patient/card',
          name: 'PatientCard',
          component: viewMap['/patient/card'],
          meta: { title: '电子就诊卡', ...routeMetaMap['/patient/card'] }
        },
        {
          path: 'patient/notifications',
          name: 'PatientNotifications',
          component: viewMap['/patient/notifications'],
          meta: { title: '消息中心', ...routeMetaMap['/patient/notifications'] }
        },
        {
          path: 'patient/invoice/:chargeId',
          name: 'PatientInvoice',
          component: viewMap['/patient/invoice/:chargeId'],
          meta: { title: '电子发票', ...routeMetaMap['/patient/invoice/:chargeId'] }
        },
        {
          path: 'patient/triage',
          name: 'PatientTriage',
          component: viewMap['/patient/triage'],
          meta: { title: '症状自查', feature: 'triage', ...routeMetaMap['/patient/triage'] }
        },
        {
          path: 'patient/self-exam',
          name: 'PatientSelfExam',
          component: viewMap['/patient/self-exam'],
          meta: { title: '自助开单', feature: 'self-exam', ...routeMetaMap['/patient/self-exam'] }
        },
        {
          path: 'patient/consultation',
          name: 'PatientConsultation',
          component: viewMap['/patient/consultation'],
          meta: { title: '在线复诊', feature: 'consultation', ...routeMetaMap['/patient/consultation'] }
        },
        {
          path: 'patient/archive',
          name: 'PatientArchive',
          component: viewMap['/patient/archive'],
          meta: { title: '健康档案', feature: 'archive', ...routeMetaMap['/patient/archive'] }
        },
        {
          path: 'patient/article/:id',
          name: 'PatientArticle',
          component: viewMap['/patient/article/:id'],
          meta: { title: '健康科普', ...routeMetaMap['/patient/article/:id'] }
        },
        {
          path: 'patient/ai',
          name: 'PatientAi',
          component: viewMap['/patient/ai'],
          meta: { title: 'AI 健康助手', ...routeMetaMap['/patient/ai'] }
        },
        {
          path: 'doctor/care',
          name: 'DoctorCare',
          component: viewMap['/doctor/care'],
          meta: { title: '随诊与评价', ...routeMetaMap['/doctor/care'] }
        }
      ]
    },
    {
      path: '/error/403',
      name: 'ForbiddenError',
      component: ErrorPage,
      props: { type: 'forbidden' },
      meta: { title: '无访问权限', errorPage: true }
    },
    {
      path: '/error/500',
      name: 'ServerError',
      component: ErrorPage,
      props: { type: 'server' },
      meta: { title: '服务暂时不可用', errorPage: true }
    },
    {
      path: '/error/network',
      name: 'NetworkError',
      component: ErrorPage,
      props: { type: 'network' },
      meta: { title: '网络连接异常', errorPage: true }
    },
    {
      path: '/404',
      name: 'NotFound',
      component: ErrorPage,
      props: { type: 'notFound' },
      meta: { title: '页面不存在', errorPage: true }
    },
    {
      path: '/:pathMatch(.*)*',
      name: 'CatchAll',
      component: ErrorPage,
      props: { type: 'notFound' },
      meta: { title: '页面不存在' }
    }
  ]
})

registerPageErrorNavigator({
  currentPath: () => router.currentRoute.value.fullPath,
  replace: location => router.replace(location)
})

router.onError((error, to) => {
  const chunkMessage = String(error?.message || '')
  const chunkLoadFailure = /failed to fetch dynamically imported module|importing a module script failed|loading chunk/i.test(chunkMessage)
  if (chunkLoadFailure) {
    navigateToPageError(createApiError({ isNetwork: true }), { from: to?.fullPath || '' })
  }
})

export function registerMenuRoutes(menus = []) {
  menus.forEach((menu) => {
    const name = `menu:${menu.path}`
    if (router.hasRoute(name)) {
      return
    }
    router.addRoute('Main', {
      path: menu.path.replace(/^\//, ''),
      name,
      component: viewMap[menu.path] || (() => import('../views/common/Placeholder.vue')),
      meta: { title: menu.title, ...(routeMetaMap[menu.path] || {}) }
    })
  })
}

export default router
