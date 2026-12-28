<template>
  <div class="silent-shell">
    <div class="inner">
      <el-icon class="spinner" :size="32"><Loading /></el-icon>
      <p>{{ statusText }}</p>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { Loading } from '@element-plus/icons-vue';
import request from '@/utils/request';
import { setToken } from '@/utils/auth';
import { useUserStore } from '@/store/modules/user';

const route = useRoute();
const router = useRouter();
const statusText = ref('正在静默登录…');

/**
 * 平台 SDK 地址。不同平台实际埋点可能略有差异，
 * 详细 API 调用以后按需替换。
 */
const SDK_URLS: Record<string, string> = {
  dingtalk: 'https://g.alicdn.com/dingding/dingtalk-jsapi/2.15.0/dingtalk.open.js',
  wecom: 'https://res.wx.qq.com/open/js/jweixin-1.2.0.js',
  // TODO: verify feishu SDK URL — 飞书 H5 SDK 版本与业务绑定，后续根据实际容器替换
  feishu: 'https://lf1-cdn-tos.bytegoofy.com/goofy/lark/op/h5-js-sdk-1.5.9.js'
};

/**
 * 动态加载一个 JS SDK（标签注入）。
 * 已经挂载过的脚本不会重复加载。
 */
function loadSdk(url: string): Promise<void> {
  return new Promise((resolve, reject) => {
    if ([...document.scripts].some((s) => s.src === url)) {
      resolve();
      return;
    }
    const s = document.createElement('script');
    s.src = url;
    s.async = true;
    s.onload = () => resolve();
    s.onerror = () => reject(new Error('SDK 加载失败: ' + url));
    document.head.appendChild(s);
  });
}

/** 当前页面 URL（去 fragment）— 平台 jsapi 签名约定 */
function currentUrlForSign(): string {
  const u = window.location.href;
  const i = u.indexOf('#');
  return i >= 0 ? u.substring(0, i) : u;
}

/** 拉取后端 jsapi-config 注入数据（仅 wecom / feishu 需要） */
async function fetchJsapiConfig(platform: string) {
  const res: any = await request({
    url: '/auth/sso/jsapi-config',
    method: 'get',
    params: { platform, url: currentUrlForSign() },
    headers: { isToken: false }
  });
  return res?.data ?? res;
}

/**
 * 获取各平台的免登授权 code。
 * - 钉钉：dd.runtime.permission.requestAuthCode（无需服务端签名）
 * - 企微：先 wx.config + wx.agentConfig（服务端签名），再 wx.invoke('getAuthCode')
 * - 飞书：先 h5sdk.config（服务端签名），再 tt.requestAccess
 */
async function fetchAuthCode(platform: string): Promise<string> {
  const w = window as any;
  switch (platform) {
    case 'dingtalk': {
      return await new Promise<string>((resolve, reject) => {
        if (!w.dd?.runtime?.permission?.requestAuthCode) {
          reject(new Error('dingtalk SDK 不可用'));
          return;
        }
        w.dd.runtime.permission.requestAuthCode({
          corpId: (route.query.corpId as string) || '',
          onSuccess: (r: any) => resolve(r?.code ?? ''),
          onFail: (e: any) => reject(new Error(e?.errorMessage ?? 'dingtalk auth failed'))
        });
      });
    }
    case 'wecom': {
      const cfg = await fetchJsapiConfig('wecom');
      // 1) wx.config —— 企业 ticket 签名
      await new Promise<void>((resolve, reject) => {
        if (!w.wx?.config) {
          reject(new Error('wecom SDK 不可用'));
          return;
        }
        w.wx.config({
          beta: true,
          debug: false,
          appId: cfg.corpId,
          timestamp: cfg.timestamp,
          nonceStr: cfg.nonceStr,
          signature: cfg.signature,
          jsApiList: ['agentConfig']
        });
        w.wx.ready(() => resolve());
        w.wx.error((err: any) => reject(new Error(err?.errMsg ?? 'wx.config failed')));
      });
      // 2) wx.agentConfig —— 应用 ticket 签名，授权 invoke('getAuthCode')
      await new Promise<void>((resolve, reject) => {
        w.wx.agentConfig({
          corpid: cfg.corpId,
          agentid: cfg.agentId,
          timestamp: cfg.timestamp,
          nonceStr: cfg.nonceStr,
          signature: cfg.agentConfigSignature,
          jsApiList: ['getAuthCode'],
          success: () => resolve(),
          fail: (err: any) => reject(new Error(err?.errMsg ?? 'wx.agentConfig failed'))
        });
      });
      // 3) 取 code
      return await new Promise<string>((resolve, reject) => {
        w.wx.invoke('getAuthCode', {}, (r: any) => {
          if (r?.err_msg && r.err_msg.indexOf('ok') >= 0) resolve(r.code ?? '');
          else reject(new Error(r?.err_msg ?? 'wecom getAuthCode failed'));
        });
      });
    }
    case 'feishu': {
      const cfg = await fetchJsapiConfig('feishu');
      const h5sdk = w.h5sdk;
      if (!h5sdk?.ready || !h5sdk?.config) {
        throw new Error('feishu SDK 不可用');
      }
      // 1) h5sdk.config —— 飞书签名
      await new Promise<void>((resolve, reject) => {
        h5sdk.config({
          appId: cfg.appId,
          timestamp: cfg.timestamp,
          nonceStr: cfg.nonceStr,
          signature: cfg.signature,
          jsApiList: ['requestAccess']
        });
        h5sdk.ready(() => resolve());
        h5sdk.error?.((err: any) => reject(new Error(err?.errMsg ?? 'h5sdk.config failed')));
      });
      // 2) tt.requestAccess 拿 code
      return await new Promise<string>((resolve, reject) => {
        w.tt?.requestAccess?.({
          appID: cfg.appId,
          scopeList: [],
          success: (r: any) => resolve(r?.code ?? ''),
          fail: (e: any) => reject(new Error(e?.errMsg ?? 'feishu requestAccess failed'))
        });
      });
    }
    default:
      throw new Error('不支持的平台: ' + platform);
  }
}

onMounted(async () => {
  const platform = (route.query.platform as string) || '';
  if (!platform || !SDK_URLS[platform]) {
    ElMessage.error('未知的 SSO 平台');
    router.replace('/login?err=' + encodeURIComponent('invalid platform'));
    return;
  }

  try {
    statusText.value = '加载平台 SDK…';
    await loadSdk(SDK_URLS[platform]);

    statusText.value = '获取授权码…';
    const code = await fetchAuthCode(platform);
    if (!code) throw new Error('未获取到授权码');

    statusText.value = '换取登录凭证…';
    const res: any = await request({
      url: '/auth/sso/silent-login',
      method: 'post',
      data: { platform, code },
      headers: { isToken: false }
    });
    const data = res?.data ?? res;
    const token =
      data?.access_token ?? data?.accessToken ?? data?.token ?? data?.data?.access_token;
    if (!token) throw new Error('未获取到登录令牌');

    setToken(token);
    try {
      await useUserStore().getInfo();
    } catch {
      /* ignore — 守卫会兜底 */
    }
    // 守卫从原始路径触发免登时会把目标塞到 redirect query；登录成功回到原路径而不是首页
    const target = (route.query.redirect as string) || '/index';
    router.replace(target);
  } catch (e: any) {
    const msg = e?.message ?? '静默登录失败';
    ElMessage.error(msg);
    router.replace('/login?err=' + encodeURIComponent(msg));
  }
});
</script>

<style scoped>
.silent-shell {
  min-height: 100vh;
  display: grid;
  place-items: center;
  background: var(--surface, #f5f7fb);
}
.inner {
  text-align: center;
  color: var(--text-muted, #707784);
  font-size: 15px;
}
.spinner {
  animation: spin 1.2s linear infinite;
  color: var(--brand-primary, var(--color-primary));
}
.inner p { margin-top: 12px; }
@keyframes spin {
  to { transform: rotate(360deg); }
}
</style>
