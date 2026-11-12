import { createSSRApp } from 'vue'
import App from './App.vue'
import { installProjectLeaveGuard } from './platform/useProjectLeaveGuard'

export function createApp() {
  installProjectLeaveGuard()
  const app = createSSRApp(App)
  return { app }
}
