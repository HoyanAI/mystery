<!--
  默认租户首页：直接复用 @/views/index.vue 的新设计
  （短期不为各租户定制；如未来需要 root 专属，再把内容写在本文件即可）
-->
<template>
  <DefaultIndex />
</template>

<script setup lang="ts">
import DefaultIndex from '@/views/index.vue';
</script>
