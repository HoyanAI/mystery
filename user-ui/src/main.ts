import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { Lazyload, Locale } from 'vant'
import zhCN from 'vant/es/locale/lang/zh-CN'
import 'vant/lib/index.css'
import './styles/tokens.css'
import App from './App.vue'
import router from './router'

Locale.use('zh-CN', zhCN)

async function bootstrap() {
  const app = createApp(App)
  // 先激活 pinia，request 拦截器 / authStore 依赖它
  app.use(createPinia())
  app.use(router)
  app.use(Lazyload)
  // 初始守卫及登录页加载完成后再挂载，避免短暂显示登录后的外层布局。
  await router.isReady()
  app.mount('#app')
}

bootstrap()
