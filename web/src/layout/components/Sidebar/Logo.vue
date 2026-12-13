<template>
  <div
    class="sidebar-logo-container"
    :class="{ collapse: collapse }"
    :style="{ backgroundColor: sideTheme === 'theme-dark' ? variables.menuBackground : variables.menuLightBackground }"
    @click="toggleSidebar"
  >
    <transition :enter-active-class="proxy?.animate.logoAnimate.enter" mode="out-in">
      <div v-if="collapse" key="collapse" class="sidebar-logo-link">
        <img v-if="displayLogo" :src="displayLogo" class="sidebar-logo" alt="tenant-logo" />
        <h1 v-else class="sidebar-title" :style="{ color: sideTheme === 'theme-dark' ? variables.logoTitleColor : variables.logoLightTitleColor }">
          {{ title }}
        </h1>
      </div>
      <div v-else key="expand" class="sidebar-logo-link">
        <img v-if="displayLogo" :src="displayLogo" class="sidebar-logo" alt="tenant-logo" />
        <h1 class="sidebar-title" :style="{ color: sideTheme === 'theme-dark' ? variables.logoTitleColor : variables.logoLightTitleColor }">
          {{ title }}
        </h1>
      </div>
    </transition>
  </div>
</template>

<script setup lang="ts">
import variables from '@/assets/styles/variables.module.scss';
import defaultLogo from '@/assets/logo/SparkOneLogo.png';
import { useSettingsStore } from '@/store/modules/settings';
import { useAppStore } from '@/store/modules/app';
import { useCurrentTenantBrandStore } from '@/store/modules/currentTenantBrand';
const { proxy } = getCurrentInstance() as ComponentInternalInstance;

defineProps({
  collapse: {
    type: Boolean,
    required: true
  }
});

const title = ref('神秘访客管理系统');
const settingsStore = useSettingsStore();
const appStore = useAppStore();
const currentTenantBrandStore = useCurrentTenantBrandStore();
const sideTheme = computed(() => settingsStore.sideTheme);
const tenantLogo = computed(() => currentTenantBrandStore.brand?.logoUrl?.trim() || '');
const displayLogo = computed(() => tenantLogo.value || defaultLogo);

// 切换侧边栏
const toggleSidebar = () => {
  appStore.toggleSideBar(false);
};

onMounted(() => {
  currentTenantBrandStore.loadBrand();
});
</script>

<style lang="scss" scoped>
.sidebarLogoFade-enter-active {
  transition: opacity 1.5s;
}

.sidebarLogoFade-enter,
.sidebarLogoFade-leave-to {
  opacity: 0;
}

.sidebar-logo-container {
  position: relative;
  width: 100%;
  height: 50px;
  line-height: 50px;
  background: var(--menuBg);
  text-align: center;
  overflow: hidden;
  cursor: pointer;
  padding: 0 var(--space-2);

  & .sidebar-logo-link {
    height: 100%;
    width: 100%;
    display: flex;
    align-items: center;
    justify-content: center;
    position: relative;
    gap: 12px;
    overflow: hidden;

    & .sidebar-logo {
      width: auto;
      height: auto;
      max-width: 120px;
      max-height: 32px;
      flex-shrink: 0;
      display: block;
      object-fit: contain;
    }

    & .sidebar-title {
      display: inline-block;
      min-width: 0;
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
      margin: 0;
      color: var(--text-primary);
      font-weight: 600;
      line-height: 50px;
      font-size: 14px;
      font-family: var(--font-sans, 'Avenir', 'Helvetica Neue', Arial, Helvetica, sans-serif);
      vertical-align: middle;
    }
  }

  &.collapse {
    .sidebar-logo {
      max-width: 100%;
    }
  }
}
</style>
