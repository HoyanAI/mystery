<template>
  <div class="app-shell">
    <Sidebar />
    <main class="shell-content">
      <slot />
    </main>
  </div>
</template>

<script setup lang="ts">
import Sidebar from './Sidebar.vue'
</script>

<style scoped>
.app-shell {
  display: grid;
  grid-template-columns: 240px 1fr;
  min-height: 100vh;
  background: var(--surface);
}
.shell-content {
  min-width: 0;
  padding: var(--space-6);
  overflow-x: hidden;
}
</style>
