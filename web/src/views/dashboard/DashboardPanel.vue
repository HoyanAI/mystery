<template>
  <div class="dashboard-panel">
    <el-row :gutter="16" class="row">
      <el-col :xs="24" :sm="12" :md="8">
        <div class="kpi">
          <span class="kpi-label">用户总数</span>
          <div class="kpi-value">{{ overview.userCount }}</div>
        </div>
      </el-col>
      <el-col :xs="24" :sm="12" :md="8">
        <div class="kpi">
          <span class="kpi-label">近 7 天活跃用户</span>
          <div class="kpi-value">{{ overview.activeUserCount }}</div>
        </div>
      </el-col>
      <el-col :xs="24" :sm="24" :md="8">
        <div class="kpi brand">
          <span class="kpi-label">租户品牌</span>
          <div class="brand-row">
            <el-image v-if="overview.logoUrl" :src="overview.logoUrl" class="brand-logo" fit="contain" />
            <span class="brand-name">{{ overview.brandName || '-' }}</span>
          </div>
          <div class="kpi-hint">租户编号：{{ overview.tenantId || '-' }}</div>
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import type { DashboardOverviewVO } from '@/api/dashboard/types';

defineProps<{
  overview: DashboardOverviewVO;
}>();
</script>

<style lang="scss" scoped>
.row {
  margin-bottom: 16px;
}
.kpi {
  background: var(--surface-lowest, #fff);
  border-radius: 12px;
  padding: 20px;
  margin-bottom: 16px;
  border: 1px solid var(--el-border-color-lighter);
}
.kpi-label {
  font-size: 13px;
  color: var(--text-muted);
}
.kpi-value {
  margin-top: 8px;
  font-size: 32px;
  font-weight: 600;
  color: var(--text-primary);
}
.kpi-hint {
  margin-top: 8px;
  font-size: 12px;
  color: var(--text-muted);
}
.brand-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 8px;
}
.brand-logo {
  width: 40px;
  height: 40px;
}
.brand-name {
  font-size: 20px;
  font-weight: 600;
  color: var(--text-primary);
}
</style>
