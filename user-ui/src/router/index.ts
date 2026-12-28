import { createRouter, createWebHashHistory, RouteRecordRaw } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { isExamNetworkError } from '@/utils/exam'

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/pages/login/index.vue'),
    meta: { title: '登录', noAuth: true }
  },
  {
    path: '/register',
    name: 'Register',
    component: () => import('@/pages/register/index.vue'),
    meta: { title: '注册', noAuth: true }
  },
  {
    path: '/',
    name: 'Home',
    component: () => import('@/pages/home/index.vue'),
    meta: { title: '首页' }
  },
  {
    path: '/profile',
    name: 'Profile',
    component: () => import('@/pages/profile/index.vue'),
    meta: { title: '个人中心' }
  },
  {
    path: '/verify',
    name: 'Verify',
    component: () => import('@/pages/verify/index.vue'),
    meta: { title: '实名认证' }
  },
  {
    path: '/invitations',
    name: 'Invitations',
    component: () => import('@/pages/invitations/index.vue'),
    meta: { title: '我的邀请' }
  },
  {
    path: '/invitations/:id',
    name: 'InvitationDetail',
    component: () => import('@/pages/invitations/detail.vue'),
    meta: { title: '邀请详情', hideTabBar: true }
  },
  {
    path: '/tasks',
    name: 'Tasks',
    component: () => import('@/pages/tasks/index.vue'),
    meta: { title: '我的任务' }
  },
  {
    path: '/tasks/:id',
    name: 'TaskDetail',
    component: () => import('@/pages/tasks/detail.vue'),
    meta: { title: '任务详情', hideTabBar: true }
  },
  {
    path: '/tasks/:id/fill',
    name: 'TaskFill',
    component: () => import('@/pages/tasks/fill.vue'),
    meta: { title: '填写', hideTabBar: true }
  },
  {
    path: '/exams/attempts/:attemptId/result',
    name: 'ExamResult',
    component: () => import('@/pages/exams/result.vue'),
    meta: { title: '考试结果', hideTabBar: true }
  },
  {
    path: '/exams/attempts/:attemptId',
    name: 'ExamPaper',
    component: () => import('@/pages/exams/paper.vue'),
    meta: { title: '考试', hideTabBar: true }
  },
  {
    path: '/exams/:target',
    name: 'ExamDetail',
    component: () => import('@/pages/exams/detail.vue'),
    meta: { title: '考试', hideTabBar: true }
  },
  {
    path: '/income',
    name: 'Income',
    component: () => import('@/pages/income/index.vue'),
    meta: { title: '我的收入' }
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/'
  }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes
})

router.beforeEach(async (to, _from, next) => {
  document.title = (to.meta.title as string) || '神秘访客'
  if (to.meta.noAuth) {
    next()
    return
  }
  const authStore = useAuthStore()
  if (!authStore.token) {
    next({ name: 'Login', query: { redirect: to.fullPath } })
    return
  }
  if (!authStore.userInfo) {
    const version = authStore.sessionVersion
    try {
      await authStore.fetchUserInfo()
    } catch (e) {
      if (to.name === 'ExamPaper' && version === authStore.sessionVersion && authStore.token && authStore.verifiedVisitorId && isExamNetworkError(e)) {
        next()
        return
      }
      if (version === authStore.sessionVersion) authStore.logout()
      next({ name: 'Login', query: { redirect: to.fullPath } })
      return
    }
  }
  next()
})

export default router
