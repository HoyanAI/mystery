<template>
  <el-scrollbar ref="scrollContainerRef" class="scroll-container" @wheel.prevent="handleScroll" @scroll="$emit('scroll')">
    <slot />
  </el-scrollbar>
</template>

<script setup lang="ts">
import { RouteLocationNormalized } from 'vue-router';
const scrollContainerRef = ref<ElScrollbarInstance>();
const scrollWrapper = computed(() => scrollContainerRef.value?.wrapRef);
defineEmits(['scroll']);

const handleScroll = (e: WheelEvent) => {
  const wrapper = scrollWrapper.value;
  if (!wrapper) return;
  const delta = Math.abs(e.deltaX) > Math.abs(e.deltaY) ? e.deltaX : e.deltaY;
  const scale = e.deltaMode === 1 ? 16 : e.deltaMode === 2 ? wrapper.clientWidth : 1;
  wrapper.scrollLeft += delta * scale;
};

const moveToTarget = (currentTag: RouteLocationNormalized) => {
  const wrapper = scrollWrapper.value;
  if (!wrapper) return;
  const tag = Array.from(wrapper.querySelectorAll<HTMLElement>('.tags-view-item')).find((item) => item.dataset.path === currentTag.path);
  if (!tag) return;

  const viewport = wrapper.getBoundingClientRect();
  const bounds = tag.getBoundingClientRect();
  if (bounds.left < viewport.left) {
    wrapper.scrollLeft += bounds.left - viewport.left;
  } else if (bounds.right > viewport.right) {
    wrapper.scrollLeft += bounds.right - viewport.right;
  }
};

defineExpose({
  moveToTarget
});
</script>

<style lang="scss" scoped>
.scroll-container {
  white-space: nowrap;
  position: relative;
  overflow: hidden;
  width: 100%;
  height: 100%;
  min-width: 0;
  :deep(.el-scrollbar__bar) {
    bottom: 0px;
  }
  :deep(.el-scrollbar__wrap) {
    height: 100%;
  }
  :deep(.el-scrollbar__view) {
    display: flex;
    align-items: center;
    gap: var(--space-1);
    min-width: 100%;
    width: max-content;
    height: 100%;
    padding-inline: var(--layout-page-padding, var(--space-4));
  }
}
</style>
