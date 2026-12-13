import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import Components from 'unplugin-vue-components/vite'
import { VantResolver } from '@vant/auto-import-resolver'
import { resolve } from 'path'
import { existsSync, readFileSync } from 'node:fs'

export default defineConfig(({ mode, command }) => {
  const env = loadEnv(mode, process.cwd())
  // 两端共用本地证书；未生成证书时保留 HTTP，生产构建不读取证书。
  const certPath = resolve(__dirname, '../.codex-tmp/certs/dev.pem')
  const keyPath = resolve(__dirname, '../.codex-tmp/certs/dev-key.pem')
  const https = command === 'serve' && existsSync(certPath) && existsSync(keyPath)
    ? { cert: readFileSync(certPath), key: readFileSync(keyPath) }
    : undefined

  // Vite 5+ 安全限制：必须显式放行 dev server 访问的 hostname。
  // 约定前缀 `.` 表示通配所有子域（.lvh.me 匹配 root.lvh.me）。
  // 切换为自定义域名时，在 .env.development 设置 VITE_ALLOWED_HOSTS 覆盖。
  const allowedHosts = (env.VITE_ALLOWED_HOSTS || '.lvh.me,.sparkone.local')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean)

  // 代理钩子：从 host 的第一段子域提取租户编码注入 X-Tenant-Code。
  // 兼容 {code}.domain 与 admin-{code}.domain 两种联调访问方式。
  // 开发环境使用，生产环境由 Nginx 注入。
  const injectTenantHeader = (proxy: any) => {
    proxy.on('proxyReq', (proxyReq: any, req: any) => {
      const host = (req.headers?.host || '').toString().toLowerCase().split(':')[0]
      const parts = host.split('.')
      let code = ''
      if (parts.length >= 3) {
        const subdomain = parts[0]
        const candidate = subdomain.startsWith('admin-') ? subdomain.slice(6) : subdomain
        if (/^[a-z0-9]+$/.test(candidate)) code = candidate
      }
      if (!code && env.VITE_DEV_TENANT_CODE) code = env.VITE_DEV_TENANT_CODE
      if (code) proxyReq.setHeader('X-Tenant-Code', code)
    })
  }

  const backend = 'http://localhost:8084'
  const baseProxy = (extra: Record<string, any> = {}) => ({
    target: backend,
    changeOrigin: true,
    configure: injectTenantHeader,
    ...extra
  })

  return {
    plugins: [vue(), Components({ resolvers: [VantResolver()] })],
    resolve: {
      alias: { '@': resolve(__dirname, 'src') },
      // 路由、状态库和组件必须共用同一套 Vue，避免残留依赖树产生独立响应式状态。
      dedupe: ['vue', 'vue-router', 'pinia', '@vue/runtime-core', '@vue/runtime-dom', '@vue/reactivity', '@vue/shared']
    },
    optimizeDeps: {
      // 首次预构建一起处理，避免路由懒加载时分批生成不同的 Vue 运行时。
      include: ['vue', 'vue-router', 'pinia', 'vant', 'vant/es', 'vant/es/locale/lang/zh-CN']
    },
    server: {
      https,
      host: '0.0.0.0',
      port: 4000,
      allowedHosts,
      proxy: {
        '/api': baseProxy(),
        '/auth': baseProxy(),
        '/system': baseProxy(),
        '/tenant': baseProxy()
      }
    }
  }
})
