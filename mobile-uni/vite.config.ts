import { defineConfig } from 'vite'
import uniModule from '@dcloudio/vite-plugin-uni'

// Node 24 会把该 CommonJS 插件包装为 default.default；Node 18/20 仍是 default 函数。
const uni = (uniModule as unknown as { default?: typeof uniModule }).default ?? uniModule

export default defineConfig({
  plugins: [uni()],
  server: {
    host: '127.0.0.1',
    port: 5175,
    strictPort: true
  }
})
