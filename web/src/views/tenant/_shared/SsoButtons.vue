<template>
  <div class="sso-buttons" v-if="platforms?.length">
    <el-button
      v-for="p in platforms"
      :key="p"
      class="sso-btn"
      :class="`sso-${p}`"
      :loading="loadingPlatform === p"
      @click="handleClick(p)"
    >
      <span class="sso-icon" :class="`sso-icon-${p}`"></span>
      <span>{{ labelOf(p) }}</span>
    </el-button>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue';
import request from '@/utils/request';
import { ElMessage } from 'element-plus';

defineProps<{ platforms: string[] }>();

const loadingPlatform = ref<string>('');

const labels: Record<string, string> = {
  dingtalk: '钉钉扫码登录',
  wecom: '企业微信扫码登录',
  feishu: '飞书扫码登录'
};
const labelOf = (p: string) => labels[p] ?? p;

async function handleClick(platform: string) {
  if (loadingPlatform.value) return;
  loadingPlatform.value = platform;
  try {
    const res: any = await request({
      url: '/auth/sso/authorize',
      method: 'get',
      params: { platform },
      headers: { isToken: false }
    });
    const url = res?.data ?? res;
    if (typeof url === 'string' && url.length > 0) {
      window.location.href = url;
    } else {
      ElMessage.error('获取授权链接失败');
    }
  } catch (e: any) {
    ElMessage.error(e?.message ?? '授权失败');
  } finally {
    loadingPlatform.value = '';
  }
}
</script>

<style scoped>
.sso-buttons {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin-top: 16px;
}
.sso-btn {
  width: 100%;
  height: 44px;
  font-weight: 500;
}
.sso-icon {
  display: inline-block;
  width: 18px;
  height: 18px;
  margin-right: 8px;
  border-radius: 4px;
  background: currentColor;
  opacity: 0.85;
  vertical-align: middle;
}
/* 不同平台主色提示（占位色条，未来可换成 SVG icon） */
.sso-dingtalk .sso-icon { background: #1677ff; }
.sso-wecom .sso-icon { background: #07c160; }
.sso-feishu .sso-icon { background: #3370ff; }
</style>
