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
