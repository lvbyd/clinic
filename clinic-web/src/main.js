import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/dist/index.css'
import './styles/theme.css'
import App from './App.vue'
import router from './router'
import permission from './directives/permission'
import './router/guard'

// 旧版字号放大开关已下线；启动时清除遗留标记，避免曾开启过的浏览器继续受旧持久化状态影响。
try {
  localStorage.removeItem('clinic_elder_mode')
} catch {
  // 浏览器禁用 localStorage 时无需清理。
}

if ('serviceWorker' in navigator && import.meta.env.PROD) {
  window.addEventListener('load', () => {
    navigator.serviceWorker.register('/sw.js').catch(() => {
      // 离线壳缓存不可用时不阻断在线业务。
    })
  })
}

const app = createApp(App)

app.directive('permission', permission)

app.use(createPinia())
app.use(router)
app.use(ElementPlus, { locale: zhCn })
app.mount('#app')
