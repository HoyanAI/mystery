<template>
  <div class="mobile-layout">
    <main class="mobile-content" :class="{ 'no-tabbar': hideTabBar }">
      <slot />
    </main>
    <MobileTabBar v-if="!hideTabBar" />
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import MobileTabBar from './MobileTabBar.vue'

const route = useRoute()
const hideTabBar = computed(() => Boolean(route.meta.hideTabBar))
</script>

<style scoped>
.mobile-layout {
  min-height: 100vh;
  min-height: 100dvh;
  display: flex;
  flex-direction: column;
  background: var(--surface);
}
.mobile-content {
  flex: 1;
  padding-bottom: calc(var(--tabbar-height) + env(safe-area-inset-bottom));
}
.mobile-content.no-tabbar {
  padding-bottom: env(safe-area-inset-bottom);
}
</style>
