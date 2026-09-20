import { createApp } from 'vue'
import { createPinia } from 'pinia'
import Vant from 'vant'
import 'vant/lib/index.css'

import App from './App.vue'
import router from './router'
import './styles/theme.css'
import { useAuthStore } from './stores/auth'

const app = createApp(App)
const pinia = createPinia()

app.use(pinia)

const bootstrap = async () => {
  const authStore = useAuthStore(pinia)
  if (authStore.token) {
    try {
      await authStore.refreshPermissions()
    } catch {
      // 请求层已经显性提示失败；清除失效会话后由路由送回登录页。
    }
  }
  app.use(router)
  app.use(Vant)
  app.mount('#app')
}

void bootstrap()
