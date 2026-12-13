<template>
  <div class="app-card" @click="$emit('click')">
    <div class="app-icon">
      <van-image
        v-if="app.appIcon"
        width="48"
        height="48"
        fit="cover"
        radius="12"
        :src="app.appIcon"
      />
      <van-icon v-else name="chat-o" size="28" color="var(--color-primary)" />
    </div>
    <div class="app-info">
      <div class="app-name">{{ app.appName }}</div>
      <div class="app-desc">{{ app.appDescription || '暂无描述' }}</div>
    </div>
  </div>
</template>

<script setup lang="ts">
defineProps<{ app: any }>()
defineEmits(['click'])
</script>

<style scoped>
.app-card {
  background: var(--surface-container-lowest);
  border-radius: 12px;
  padding: 16px;
  cursor: pointer;
  transition: box-shadow 0.2s;
}

.app-card:active {
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.1);
}

.app-icon {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  background: var(--color-primary-soft);
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 10px;
}

.app-name {
  font-size: var(--fs-sub);
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: 4px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.app-desc {
  font-size: var(--fs-caption);
  color: var(--text-muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
