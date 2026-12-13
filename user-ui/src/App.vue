<template>
  <router-view v-if="bare" />
  <component :is="isMobile ? MobileLayout : AppShell" v-else>
    <router-view />
  </component>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import AppShell from '@/components/layout/AppShell.vue'
import MobileLayout from '@/components/layout/MobileLayout.vue'
import { useBreakpoint } from '@/composables/useBreakpoint'

const route = useRoute()
const { isMobile } = useBreakpoint()

const bare = computed(() => Boolean(route.meta.noAuth) || Boolean(route.meta.noShell))
</script>

<style>
* {
  margin: 0;
  padding: 0;
  box-sizing: border-box;
  -webkit-tap-highlight-color: transparent;
}

html {
  /* 底部安全区由 MobileLayout 和 MobileTabBar 处理，这里再加会重复 */
  padding: env(safe-area-inset-top) env(safe-area-inset-right) 0 env(safe-area-inset-left);
}

body {
  font-family: var(--font-sans);
  -webkit-font-smoothing: antialiased;
  -moz-osx-font-smoothing: grayscale;
  background: var(--surface);
  color: var(--text-primary);
  overscroll-behavior: none;
}

#app {
  min-height: 100vh;
  min-height: 100dvh;
}
</style>
