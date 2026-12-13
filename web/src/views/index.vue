<template>
  <div class="app-container tenant-home" v-loading="loading">
    <PageHeader title="概览" subtitle="系统核心指标" />

    <DashboardPanel :overview="overview" />
  </div>
</template>

<script setup name="Index" lang="ts">
import { onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import PageHeader from '@/components/common/PageHeader.vue';
import DashboardPanel from '@/views/dashboard/DashboardPanel.vue';
import { fetchOverview } from '@/api/dashboard';
import type { DashboardOverviewVO } from '@/api/dashboard/types';

const loading = ref(false);

const overview = ref<DashboardOverviewVO>({
  tenantId: '',
  brandName: '',
  logoUrl: null,
  userCount: 0,
  activeUserCount: 0
});

const loadData = async () => {
  loading.value = true;
  try {
    const res = await fetchOverview();
    overview.value = res.data;
  } catch (e: any) {
    ElMessage.warning('加载首页数据失败');
  } finally {
    loading.value = false;
  }
};

onMounted(() => loadData());
</script>

<style lang="scss" scoped>
.tenant-home {
  padding: var(--space-5);
  background: var(--surface);
  min-height: calc(100vh - 60px);
}
</style>
