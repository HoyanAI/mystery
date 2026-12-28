<template>
  <div class="ti-page">
    <div class="ti-card">
      <div class="ti-logo">S1</div>
      <h1 class="ti-title">站点未启用</h1>
      <p class="ti-desc">
        当前域名 <b>{{ host }}</b> 未配置任何可用租户，
        因此无法登录平台。
      </p>
      <p class="ti-hint">如需访问，请联系平台管理员开通对应租户站点。</p>
      <div class="ti-divider"></div>
      <p class="ti-foot">© {{ year }} 神秘访客管理系统</p>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue';
const host = ref(typeof window !== 'undefined' ? window.location.hostname : '');
const year = new Date().getFullYear();
</script>

<style scoped>
.ti-page {
  min-height: 100vh;
  display: grid;
  place-items: center;
  background: linear-gradient(155deg, var(--color-brand-deep) 0%, var(--color-brand-primary) 55%, var(--color-brand-primary) 100%);
  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'PingFang SC', 'Microsoft YaHei', sans-serif;
  padding: 24px;
  color: #1a1c1e;
}
.ti-card {
  width: 100%;
  max-width: 460px;
  background: #fff;
  border-radius: 24px;
  padding: 40px 36px;
  box-shadow: 0 20px 60px rgba(10, 14, 24, 0.18);
  text-align: center;
}
.ti-logo {
  width: 56px;
  height: 56px;
  border-radius: 14px;
  background: linear-gradient(155deg, var(--color-brand-deep), var(--color-brand-primary));
  color: #fff;
  font-weight: 700;
  font-size: 22px;
  display: grid;
  place-items: center;
  margin: 0 auto 24px;
}
.ti-title {
  margin: 0 0 12px;
  font-size: 26px;
  font-weight: 700;
  letter-spacing: -0.01em;
}
.ti-desc {
  margin: 0 0 8px;
  font-size: 15px;
  line-height: 1.6;
  color: #444a55;
}
.ti-desc b {
  color: var(--color-brand-deep);
  font-weight: 600;
  word-break: break-all;
}
.ti-hint {
  margin: 0;
  font-size: 14px;
  color: #707784;
  line-height: 1.6;
}
.ti-divider {
  height: 1px;
  background: #e3e6ef;
  margin: 28px 0 16px;
}
.ti-foot {
  margin: 0;
  font-size: 12px;
  color: #9aa0ad;
}
</style>
