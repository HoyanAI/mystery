import { defineConfig, loadEnv } from 'vite';
import createPlugins from './vite/plugins';
import autoprefixer from 'autoprefixer'; // css自动添加兼容性前缀
import path from 'path';
import { existsSync, readFileSync } from 'node:fs';

export default defineConfig(({ mode, command }) => {
  const env = loadEnv(mode, process.cwd());
  // 两端共用本地证书；未生成证书时保留 HTTP，生产构建不读取证书。
  const certPath = path.resolve(__dirname, '../.codex-tmp/certs/dev.pem');
  const keyPath = path.resolve(__dirname, '../.codex-tmp/certs/dev-key.pem');
  const https = command === 'serve' && existsSync(certPath) && existsSync(keyPath)
    ? { cert: readFileSync(certPath), key: readFileSync(keyPath) }
    : undefined;

  // Vite 5+ 安全限制：显式放行 dev server 访问的 hostname。
  // 前缀 `.` 表示通配所有子域。切换为自定义域名时在 .env.development 设置
  // VITE_ALLOWED_HOSTS=".your-domain.com" 覆盖。
  const allowedHosts = (env.VITE_ALLOWED_HOSTS || '.lvh.me,.sparkone.local')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);

  return {
    // 部署生产环境和开发环境下的URL。
    // 默认情况下，vite 会假设你的应用是被部署在一个域名的根路径上
    // 例如 https://www.ruoyi.vip/。如果应用被部署在一个子路径上，你就需要用这个选项指定这个子路径。例如，如果你的应用被部署在 https://www.ruoyi.vip/admin/，则设置 baseUrl 为 /admin/。
    base: env.VITE_APP_CONTEXT_PATH,
    resolve: {
      alias: {
        '@': path.resolve(__dirname, './src')
      },
      extensions: ['.mjs', '.js', '.ts', '.jsx', '.tsx', '.json', '.vue']
    },
    // https://cn.vitejs.dev/config/#resolve-extensions
    plugins: createPlugins(env, command === 'build'),
    // 构建配置
    build: {
      minify: 'esbuild', // 使用esbuild压缩，避免terser依赖问题
      rollupOptions: {
        output: {
          // 恢复代码分割以避免单个chunk过大导致解析问题
          manualChunks: (id) => {
            if (id.includes('node_modules')) {
              if (id.includes('echarts') || id.includes('zrender')) return 'echarts';
              if (id.includes('element-plus')) return 'element-plus';
              if (id.includes('vxe-table') || id.includes('vxe-pc-ui')) return 'vxe-table';
              if (id.includes('highlight.js')) return 'highlight';
              if (id.includes('@iconify')) return 'iconify';
              return 'vendor';
            }
          },
          // 确保输出文件使用UTF-8编码
          charset: 'utf8'
        }
      },
      // 确保构建目标支持ES2020
      target: 'es2020'
    },
    server: {
      https,
      host: '0.0.0.0',
      port: Number(env.VITE_APP_PORT),
      allowedHosts,
      open: true,
      proxy: {
        [env.VITE_APP_BASE_API]: {
          target: 'http://localhost:8084',
          changeOrigin: true,
          ws: true,
          rewrite: (path) => path.replace(new RegExp('^' + env.VITE_APP_BASE_API), ''),
          configure: (proxy: any) => {
            // 开发环境：把当前访问的 admin-{code}.xxx 域名中的租户编码注入到后端请求头，
            // 方便后端 tenant-resolve 过滤器工作。生产环境由 Nginx 注入。
            proxy.on('proxyReq', (proxyReq: any, req: any) => {
              const host = (req.headers?.host || '').toString().toLowerCase();
              const m = host.match(/^admin-([a-z0-9]+)\./);
              if (m) {
                proxyReq.setHeader('X-Tenant-Code', m[1]);
              } else {
                // 本地开发兜底：允许通过自定义 header 或 env 指定
                const devCode = env.VITE_DEV_TENANT_CODE;
                if (devCode) proxyReq.setHeader('X-Tenant-Code', devCode);
              }
            });
          }
        }
      }
    },
    css: {
      preprocessorOptions: {
        scss: {
          // additionalData: '@use "@/assets/styles/variables.module.scss as *";'
          // javascriptEnabled: true
          api: 'modern-compiler'
        }
      },
      postcss: {
        plugins: [
          // 浏览器兼容性
          autoprefixer(),
          {
            postcssPlugin: 'internal:charset-removal',
            AtRule: {
              charset: (atRule) => {
                atRule.remove();
              }
            }
          }
        ]
      }
    },
    // 预编译
    optimizeDeps: {
      include: [
        'vue',
        'vue-router',
        'pinia',
        'axios',
        '@vueuse/core',
        'echarts',
        'vue-i18n',
        '@vueup/vue-quill',
        'image-conversion',
        'element-plus/es/components/**/css'
      ]
    }
  };
});
