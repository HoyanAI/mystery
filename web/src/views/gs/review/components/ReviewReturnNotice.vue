<template>
  <el-button v-if="pending > 0" class="review-return-notice" type="danger" plain size="small" @click="showReturns">
    审核退回待处理 {{ pending }}
  </el-button>
</template>

<script setup lang="ts" name="ReviewReturnNotice">
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { getPendingReturnCount } from '@/api/gs/review';
import { useDynamicTenantStore } from '@/store/modules/dynamicTenant';
import { useUserStore } from '@/store/modules/user';
import { checkPermi } from '@/utils/permission';
import { DEFAULT_TENANT_ID } from '../../common/tenant';

const user = useUserStore();
const tenant = useDynamicTenantStore();
const router = useRouter();
const route = useRoute();
const workbench = '/gs-review/workbench';
const pending = ref(0);
const brand = computed(() => {
  if (user.tenantId !== DEFAULT_TENANT_ID || !tenant.tenantId || tenant.tenantId === DEFAULT_TENANT_ID) return '';
  return checkPermi(['gs:review:list']) && checkPermi(['gs:review:judge']) ? tenant.tenantId : '';
});

watch(brand, (id, _, onCleanup) => {
  pending.value = 0;
  if (!id) return;

  let requestId = 0;
  const refresh = async () => {
    if (document.hidden) return;
    const current = ++requestId;
    try {
      const res = await getPendingReturnCount();
      if (current === requestId && id === brand.value) pending.value = res.data;
    } catch {
      // 临时网络故障时保留本品牌上次成功的计数，下一轮重试。
    }
  };
  refresh();
  const timer = window.setInterval(refresh, 60_000);
  document.addEventListener('visibilitychange', refresh);
  window.addEventListener('gs:refresh-review-returns', refresh);
  onCleanup(() => {
    requestId++;
    window.clearInterval(timer);
    document.removeEventListener('visibilitychange', refresh);
    window.removeEventListener('gs:refresh-review-returns', refresh);
  });
}, { immediate: true });

function showReturns() {
  if (route.path === workbench) {
    window.dispatchEvent(new Event('gs:show-review-returns'));
  } else {
    router.push({ path: workbench, query: { pendingReturn: '1' } });
  }
}
</script>

<style scoped>
.review-return-notice {
  margin-left: auto;
  flex-shrink: 0;
}
</style>
