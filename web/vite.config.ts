import { defineConfig, loadEnv } from 'vite';
import createPlugins from './vite/plugins';
import autoprefixer from 'autoprefixer'; // css自动添加兼容性前缀
import path from 'path';
import { existsSync, readFileSync } from 'node:fs';

/**
 * 问卷设计器页面及其自研组件：只有这些文件引用的第三方依赖（form-create、vant、codemirror 等）进独立分包 gs-designer，
 * 不进入口加载的 vendor 包。判断方法：模块的所有引用者（静态与动态）都来自设计器页面时才归入。
 */
const DESIGNER_SOURCE = /[\\/]src[\\/]views[\\/]gs[\\/]questionnaire[\\/](designer\.vue|kit[\\/])/;

/**
 * 只有设计器用到的 Element Plus 组件目录。它们经 element-plus 总入口也能被 main.ts 等引用到，
 * 引用者判断会把它们当成共用模块，所以按路径单独指定。新增或移除设计器用到的组件时同步检查。
 */
const DESIGNER_ONLY_ELEMENT = /[\\/]element-plus[\\/]es[\\/]components[\\/](cascader|cascader-panel|collapse|popconfirm|time-select|transfer|container|slider)[\\/]/;

const createDesignerOnlyChecker = (getModuleInfo: (id: string) => any) => {
  const known = new Map<string, boolean>();
  const visit = (id: string, path: Set<string>): boolean => {
    if (DESIGNER_SOURCE.test(id)) return true;
    const cached = known.get(id);
    if (cached !== undefined) return cached;
    if (path.has(id)) return true; // 环：按乐观处理，由其余引用者决定
    const info = getModuleInfo(id);
    if (!info || info.isEntry) return false;
    const importers: string[] = [...(info.importers ?? []), ...(info.dynamicImporters ?? [])];
    if (!importers.length) return false;
    path.add(id);
    const result = importers.every((i) => visit(i, path));
    path.delete(id);
    // 只缓存确定的结果：false 总是确定的，true 只在不依赖环的乐观假设时才缓存（路径为空）
    if (!result || path.size === 0) known.set(id, result);
    return result;
  };
  return (id: string) => visit(id, new Set());
};

export default defineConfig(({ mode, command }) => {
  let designerOnly: ((id: string) => boolean) | undefined;
  const isDesignerOnly = (id: string, getModuleInfo: (id: string) => any) => {
    designerOnly ??= createDesignerOnlyChecker(getModuleInfo);
    return designerOnly(id);
  };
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
          manualChunks: (id, { getModuleInfo }) => {
            if (id.includes('node_modules')) {
              if (DESIGNER_ONLY_ELEMENT.test(id) || isDesignerOnly(id, getModuleInfo)) return 'gs-designer';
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
