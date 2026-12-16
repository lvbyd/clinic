import { createRouter, createWebHistory } from 'vue-router'
import MainLayout from '../layout/MainLayout.vue'

const viewMap = {
  '/dashboard': () => import('../views/dashboard/index.vue'),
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
  '/doctor/care': () => import('../views/clinic/care-assistant.vue'),
  '/basic/department': () => import('../views/basic/department.vue'),
  '/basic/employee': () => import('../views/basic/employee.vue'),
  '/basic/medicine': () => import('../views/basic/medicine.vue'),
  '/basic/patient': () => import('../views/basic/patient.vue'),
  '/system': () => import('../views/system/index.vue')
}

const router = createRouter({
  history: createWebHistory(),
  routes: [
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
      path: '/',
      name: 'Main',
      component: MainLayout,
      redirect: '/dashboard',
      children: [
        {
          path: 'dashboard',
          name: 'Dashboard',
          component: () => import('../views/dashboard/index.vue'),
          meta: { title: '工作台' }
        },
        {
          path: 'schedule',
          name: 'menu:/schedule',
          component: () => import('../views/schedule/index.vue'),
          meta: { title: '排班号源' }
        },
        {
          path: 'clinic/visit/:regId',
          name: 'ClinicVisit',
          component: () => import('../views/clinic/visit.vue'),
          meta: { title: '接诊详情' }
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
          meta: { title: '在线挂号' }
        },
        {
          path: 'patient/appointments',
          name: 'menu:/patient/appointments',
          component: () => import('../views/patient/appointments.vue'),
          meta: { title: '我的挂号' }
        },
        {
          path: 'patient/slips',
          name: 'menu:/patient/slips',
          component: () => import('../views/patient/slips.vue'),
          meta: { title: '医生处方单' }
        },
        {
          path: 'patient/prescriptions',
          name: 'menu:/patient/prescriptions',
          component: () => import('../views/patient/prescriptions.vue'),
          meta: { title: '缴费取药' }
        },
        {
          path: 'patient/hospital',
          name: 'menu:/patient/hospital',
          component: () => import('../views/patient/hospital.vue'),
          meta: { title: '医院信息' }
        },
        {
          path: 'patient/profile',
          name: 'menu:/patient/profile',
          component: () => import('../views/patient/profile.vue'),
          meta: { title: '个人中心' }
        },
        {
          path: 'patient/exams',
          name: 'menu:/patient/exams',
          component: viewMap['/patient/exams'],
          meta: { title: '检查报告' }
        },
        {
          path: 'patient/family',
          name: 'PatientFamily',
          component: viewMap['/patient/family'],
          meta: { title: '就诊人管理' }
        },
        {
          path: 'patient/card',
          name: 'PatientCard',
          component: viewMap['/patient/card'],
          meta: { title: '电子就诊卡' }
        },
        {
          path: 'patient/notifications',
          name: 'PatientNotifications',
          component: viewMap['/patient/notifications'],
          meta: { title: '消息中心' }
        },
        {
          path: 'patient/invoice/:chargeId',
          name: 'PatientInvoice',
          component: viewMap['/patient/invoice/:chargeId'],
          meta: { title: '电子发票' }
        },
        {
          path: 'patient/triage',
          name: 'PatientTriage',
          component: viewMap['/patient/triage'],
          meta: { title: '症状自查', feature: 'triage' }
        },
        {
          path: 'patient/self-exam',
          name: 'PatientSelfExam',
          component: viewMap['/patient/self-exam'],
          meta: { title: '自助开单', feature: 'self-exam' }
        },
        {
          path: 'patient/consultation',
          name: 'PatientConsultation',
          component: viewMap['/patient/consultation'],
          meta: { title: '在线复诊', feature: 'consultation' }
        },
        {
          path: 'patient/archive',
          name: 'PatientArchive',
          component: viewMap['/patient/archive'],
          meta: { title: '健康档案', feature: 'archive' }
        },
        {
          path: 'patient/article/:id',
          name: 'PatientArticle',
          component: viewMap['/patient/article/:id'],
          meta: { title: '健康科普' }
        },
        {
          path: 'doctor/care',
          name: 'DoctorCare',
          component: viewMap['/doctor/care'],
          meta: { title: '随诊与评价' }
        }
      ]
    },
    {
      path: '/404',
      name: 'NotFound',
      component: () => import('../views/error/404.vue')
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: '/404'
    }
  ]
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
      meta: { title: menu.title }
    })
  })
}

export default router
