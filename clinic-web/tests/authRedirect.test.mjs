import test from 'node:test'
import assert from 'node:assert/strict'
import { createMemoryHistory, createRouter } from 'vue-router'
import {
  authSwitchLocation,
  resolvePostAuthLocation,
  safeRedirect
} from '../src/utils/authRedirect.js'

const Empty = { template: '<div />' }
const router = createRouter({
  history: createMemoryHistory(),
  routes: [
    { path: '/patient/booking', name: 'Booking', component: Empty },
    { path: '/patient/home', name: 'PatientHome', component: Empty },
    { path: '/login', name: 'Login', component: Empty },
    { path: '/:pathMatch(.*)*', name: 'CatchAll', component: Empty }
  ]
})

test('post-auth redirect keeps booking preset query and hash', () => {
  const location = resolvePostAuthLocation(
    router,
    '/patient/booking?deptId=12&doctorName=%E6%9D%8E%E5%8C%BB%E7%94%9F&from=portal#time',
    '/patient/home'
  )

  assert.deepEqual(location, {
    path: '/patient/booking',
    query: {
      deptId: '12',
      doctorName: '李医生',
      from: 'portal'
    },
    hash: '#time',
    replace: true
  })
})

test('login and register switch links preserve the redirect parameter', () => {
  const redirect = '/patient/booking?deptId=12&doctorName=%E6%9D%8E%E5%8C%BB%E7%94%9F'

  assert.deepEqual(authSwitchLocation('/register', redirect), {
    path: '/register',
    query: { redirect }
  })
  assert.deepEqual(authSwitchLocation('/login', redirect), {
    path: '/login',
    query: { redirect }
  })
})

test('only same-origin absolute paths are accepted as redirects', () => {
  assert.equal(safeRedirect('/patient/booking?deptId=1'), '/patient/booking?deptId=1')
  assert.equal(safeRedirect('//evil.example/path'), null)
  assert.equal(safeRedirect('/\\evil.example/path'), null)
  assert.equal(safeRedirect('https://evil.example/path'), null)
  assert.equal(safeRedirect(['/patient/home']), '/patient/home')
})
