import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { Lazyload, Locale } from 'vant'
import zhCN from 'vant/es/locale/lang/zh-CN'
import formCreate from '@form-create/vant'
import installFormComponents from '@form-create/vant/auto-import'
import GsAttachment from './components/gs/GsAttachment.vue'
import GsDictation from './components/gs/GsDictation.vue'
import GsRating from './components/gs/GsRating.vue'
import 'vant/lib/index.css'
import './styles/tokens.css'
import App from './App.vue'
import router from './router'

Locale.use('zh-CN', zhCN)
installFormComponents(formCreate)
formCreate.component('gsAttachment', GsAttachment)
formCreate.component('gsDictation', GsDictation)
formCreate.component('gsRating', GsRating)

async function bootstrap() {
  const app = createApp(App)
  // 先激活 pinia，request 拦截器 / authStore 依赖它
  app.use(createPinia())
  app.use(formCreate)
  app.use(router)
  app.use(Lazyload)
  // 初始守卫及登录页加载完成后再挂载，避免短暂显示登录后的外层布局。
  await router.isReady()
  app.mount('#app')
}

bootstrap()
