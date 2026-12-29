<template>
  <div :class="classObj" class="app-wrapper" :style="{ '--current-color': theme }">
    <div v-if="device === 'mobile' && sidebar.opened" class="drawer-bg" @click="handleClickOutside" />
    <side-bar
      v-if="!sidebar.hide"
      id="app-sidebar"
      :inert="device === 'mobile' && !sidebar.opened"
      class="sidebar-container"
      @set-layout="setLayout"
    />
    <div :class="{ sidebarHide: sidebar.hide }" class="main-container">
      <div class="content-header">
        <div class="page-tools">
          <button
            v-if="device === 'mobile' && !sidebar.hide"
            type="button"
            class="menu-toggle"
            :aria-label="sidebar.opened ? '收起菜单' : '展开菜单'"
            :aria-expanded="sidebar.opened"
            aria-controls="app-sidebar"
            @click="appStore.toggleSideBar(false)"
          >
            <el-icon><Expand /></el-icon>
          </button>
          <tags-view v-if="needTagsView" class="page-tags" />
          <breadcrumb v-else />
          <screenfull />
        </div>
      </div>
      <app-main />
      <settings ref="settingRef" />
    </div>
  </div>
</template>

<script setup lang="ts">
import SideBar from './components/Sidebar/index.vue';
import { AppMain, Settings, TagsView } from './components';
import { useAppStore } from '@/store/modules/app';
import { useSettingsStore } from '@/store/modules/settings';
import { initSSE } from '@/utils/sse';
import Breadcrumb from '@/components/Breadcrumb/index.vue';
import Screenfull from '@/components/Screenfull/index.vue';
import { Expand } from '@element-plus/icons-vue';

const settingsStore = useSettingsStore();
const appStore = useAppStore();
const route = useRoute();
const theme = computed(() => settingsStore.theme);
const sidebar = computed(() => appStore.sidebar);
const device = computed(() => appStore.device);
const needTagsView = computed(() => settingsStore.tagsView);

const classObj = computed(() => ({
  hideSidebar: !sidebar.value.opened,
  openSidebar: sidebar.value.opened,
  withoutAnimation: sidebar.value.withoutAnimation,
  mobile: device.value === 'mobile'
}));

const { width } = useWindowSize();
const WIDTH = 992; // refer to Bootstrap's responsive design

// 只在进入窄屏时自动收起，避免监听菜单状态导致手动展开后立即关闭。
watch(
  () => width.value <= WIDTH,
  (mobile) => {
    appStore.toggleDevice(mobile ? 'mobile' : 'desktop');
    if (mobile) appStore.closeSideBar({ withoutAnimation: true });
  },
  { immediate: true }
);

watch(
  () => route.fullPath,
  () => {
    if (device.value === 'mobile' && sidebar.value.opened) handleClickOutside();
  }
);

const settingRef = ref<InstanceType<typeof Settings>>();

onMounted(() => {
  initSSE(import.meta.env.VITE_APP_BASE_API + '/resource/sse');
});

const handleClickOutside = () => {
  appStore.closeSideBar({ withoutAnimation: false });
};

const setLayout = () => {
  settingRef.value?.openSetting();
};
</script>

<style lang="scss" scoped>
@use '@/assets/styles/mixin.scss';
@use '@/assets/styles/variables.module.scss' as *;

.app-wrapper {
  --layout-page-padding: var(--space-4);
  @include mixin.clearfix;
  position: relative;
  height: 100%;
  width: 100%;

  &.mobile.openSidebar {
    position: fixed;
    top: 0;
  }
}

@media (min-width: 1920px) {
  .app-wrapper {
    --layout-page-padding: var(--space-5);
  }
}

.drawer-bg {
  background: #000;
  opacity: 0.3;
  width: 100%;
  top: 0;
  height: 100%;
  position: absolute;
  z-index: 999;
}

.content-header {
  flex-shrink: 0;
}

.page-tools {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: var(--touch-min);
  gap: var(--space-2);
  padding: 0 var(--layout-page-padding);
  background: var(--surface-container-lowest);
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.page-tools :deep(.app-breadcrumb.el-breadcrumb) {
  flex: 1;
  min-width: 0;
  margin-left: 0;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.page-tags {
  flex: 1;
  min-width: 0;
}

.page-tools :deep(.screenfull-button) {
  flex-shrink: 0;
}

.menu-toggle {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: var(--touch-min);
  height: var(--touch-min);
  font-size: var(--menu-icon-size);
  color: var(--text-secondary);
  background: transparent;
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;

  &:hover,
  &:focus-visible {
    background: var(--surface-container-low);
    color: var(--color-primary);
  }
}
</style>
