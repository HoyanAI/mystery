<template>
  <div class="callback-shell">
    <div class="inner">
      <el-icon class="spinner" :size="32"><Loading /></el-icon>
      <p>正在登录…</p>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { Loading } from '@element-plus/icons-vue';
import request from '@/utils/request';
import { setToken } from '@/utils/auth';
import { useUserStore } from '@/store/modules/user';

const route = useRoute();
const router = useRouter();

/**
 * SSO 外部授权回调：
 * 1. 读取 ?code & ?state
 * 2. POST /auth/sso/callback 换取平台 token
 * 3. 写入本地 token 并跳转 /index
 */
onMounted(async () => {
  const code = route.query.code as string | undefined;
  const state = route.query.state as string | undefined;
  if (!code || !state) {
    router.replace('/login?err=' + encodeURIComponent('invalid callback'));
    return;
  }
  try {
    const res: any = await request({
      url: '/auth/sso/callback',
      method: 'post',
      data: { code, state },
      headers: { isToken: false }
    });
    const data = res?.data ?? res;
    const token =
      data?.access_token ?? data?.accessToken ?? data?.token ?? data?.data?.access_token;
    if (!token) throw new Error('未获取到登录令牌');

    setToken(token);
    // 触发 user store 拉取用户信息（失败不阻塞跳转，permission.ts 的路由守卫会兜底重试）
    try {
      await useUserStore().getInfo();
    } catch {
      /* ignore */
    }
    router.replace('/index');
  } catch (e: any) {
    const msg = e?.message ?? '登录失败';
    ElMessage.error(msg);
    router.replace('/login?err=' + encodeURIComponent(msg));
  }
});
</script>

<style scoped>
.callback-shell {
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
