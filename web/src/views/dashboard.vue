<template>
  <div class="dashboard-wrapper">
    <component :is="dashboardComponent" v-if="dashboardComponent" />
    <DefaultDashboard v-else />
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, shallowRef } from 'vue';
import { getConfigKey } from '@/api/system/config';
import DefaultDashboard from '@/views/index.vue';

const dashboardComponent = shallowRef(null);

const loadDashboard = async () => {
  try {
    const res = await getConfigKey('system.dashboard.component') as any;
    const componentPath = res?.data;
    if (componentPath) {
      // 动态导入组件
      const importPath = componentPath.replace('views/', '@/views/');
      const module = await import(/* @vite-ignore */ `${importPath}`);
      dashboardComponent.value = module.default;
    }
  } catch (e) {
    console.warn('Failed to load dashboard config, using default', e);
  }
};

onMounted(() => {
  loadDashboard();
});
</script>

<style scoped>
.dashboard-wrapper {
  height: 100%;
}
</style>
