import { to as tos } from 'await-to-js';
import router from './router';
import NProgress from 'nprogress';
import 'nprogress/nprogress.css';
import { getToken } from '@/utils/auth';
import { isHttp, isPathMatch } from '@/utils/validate';
import { isRelogin } from '@/utils/request';
import { useUserStore } from '@/store/modules/user';
import { useSettingsStore } from '@/store/modules/settings';
import { usePermissionStore } from '@/store/modules/permission';
import { ElMessage } from 'element-plus/es';

NProgress.configure({ showSpinner: false });
const whiteList = [
  '/login',
  '/register',
  '/social-callback',
  '/sso-callback',
  '/silent',
  '/register*',
  '/register/*'
];

const isWhiteList = (path: string) => {
  return whiteList.some((pattern) => isPathMatch(pattern, path));
};

/**
 * SSO 容器 UA 识别。命中表示页面跑在企微 / 钉钉 / 飞书内嵌浏览器里，
 * 路由守卫会优先把用户导到 /silent?platform=X 走 SDK 免登。
 */
const SSO_UA_PATTERNS: Record<string, RegExp> = {
  wecom: /wxwork/i,
  dingtalk: /DingTalk/i,
  feishu: /Lark/i
};

const detectSsoPlatform = (): string | null => {
  const ua = (typeof navigator !== 'undefined' && navigator.userAgent) || '';
  for (const [platform, pattern] of Object.entries(SSO_UA_PATTERNS)) {
    if (pattern.test(ua)) return platform;
  }
  return null;
};

router.beforeEach(async (to, from, next) => {
  NProgress.start();
  if (getToken()) {
    to.meta.title && useSettingsStore().setTitle(to.meta.title as string);
    /* has token*/
    if (to.path === '/login') {
      next({ path: '/' });
      NProgress.done();
    } else if (isWhiteList(to.path)) {
      next();
    } else {
      if (useUserStore().roles.length === 0) {
        isRelogin.show = true;
        // 判断当前用户是否已拉取完user_info信息
        const [err] = await tos(useUserStore().getInfo());
        if (err) {
          await useUserStore().logout();
          ElMessage.error(err);
          next({ path: '/' });
        } else {
          isRelogin.show = false;
          const accessRoutes = await usePermissionStore().generateRoutes();
          // 根据roles权限生成可访问的路由表
          accessRoutes.forEach((route) => {
            if (!isHttp(route.path)) {
              router.addRoute(route); // 动态添加可访问路由表
            }
          });
          // @ts-expect-error hack方法 确保addRoutes已完成
          next({ path: to.path, replace: true, params: to.params, query: to.query, hash: to.hash, name: to.name as string }); // hack方法 确保addRoutes已完成
        }
      } else {
        next();
      }
    }
  } else {
    // 没有token
    if (isWhiteList(to.path)) {
      // 在免登录白名单，直接进入
      next();
    } else {
      const ssoPlatform = detectSsoPlatform();
      if (ssoPlatform) {
        // 在 SSO 容器内（企微/钉钉/飞书）→ 优先走 SDK 免登；失败时 SilentLogin 自身会兜底回 /login
        const redirect = encodeURIComponent(to.fullPath || '/');
        next(`/silent?platform=${ssoPlatform}&redirect=${redirect}`);
        return;
      }
      const redirect = encodeURIComponent(to.fullPath || '/');
      next(`/login?redirect=${redirect}`); // 否则全部重定向到登录页
      NProgress.done();
    }
  }
});

router.afterEach(() => {
  NProgress.done();
});
