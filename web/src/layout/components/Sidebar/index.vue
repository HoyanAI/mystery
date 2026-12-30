<template>
  <div :class="{ 'has-logo': showLogo }" :style="{ backgroundColor: bgColor }" class="sidebar-wrapper">
    <logo v-if="showLogo" :collapse="isCollapse" />
    <el-scrollbar :class="sideTheme" wrap-class="scrollbar-wrapper" class="menu-scrollbar">
      <transition :enter-active-class="proxy?.animate.menuSearchAnimate.enter" mode="out-in">
        <el-menu
          :default-active="activeMenu"
          :collapse="isCollapse"
          :background-color="bgColor"
          :text-color="textColor"
          :unique-opened="true"
          :active-text-color="theme"
          :collapse-transition="false"
          mode="vertical"
        >
          <sidebar-item v-for="(r, index) in sidebarRouters" :key="r.path + index" :item="r" :base-path="r.sidebarBasePath ?? r.path" />
        </el-menu>
      </transition>
    </el-scrollbar>

    <!-- 底部功能区 -->
    <div class="sidebar-bottom" :style="{ backgroundColor: bgColor }">
      <!-- 超管常驻租户徽章：独立一行，点击弹出切换器 -->
      <el-popover
        v-if="canSwitch && tenantEnabled"
        placement="right-end"
        :width="300"
        trigger="click"
        popper-class="tenant-switcher-popover"
      >
        <template #reference>
          <div class="tenant-badge" :class="{ collapsed: isCollapse, 'is-dynamic': isDynamicTenant }">
            <svg-icon :icon-class="solarMenuIcon('buildings-2')" class="tenant-badge__icon" />
            <template v-if="!isCollapse">
              <div class="tenant-badge__text">
                <span class="tenant-badge__label">当前租户</span>
                <span class="tenant-badge__name">{{ currentTenantName || '默认 (root)' }}</span>
              </div>
              <el-icon class="tenant-badge__arrow"><CaretBottom /></el-icon>
            </template>
          </div>
        </template>
        <div class="tenant-switcher">
          <div class="tenant-switcher__title">切换租户视角</div>
          <div class="tenant-switcher__hint" v-if="isDynamicTenant">
            正在以 <b>{{ currentTenantName }}</b> 身份浏览
          </div>
          <el-select
            v-model="companyName"
            class="tenant-switcher__select"
            filterable
            clearable
            placeholder="搜索租户..."
            @change="dynamicTenantEvent"
            @clear="dynamicClearEvent"
          >
            <el-option
              v-for="item in tenantList"
              :key="item.tenantId"
              :label="item.companyName"
              :value="item.tenantId"
            />
          </el-select>
          <el-button
            v-if="isDynamicTenant"
            class="tenant-switcher__reset"
            size="small"
            type="primary"
            link
            @click="dynamicClearEvent"
          >
            <el-icon><RefreshLeft /></el-icon>
            <span>返回默认视角</span>
          </el-button>
        </div>
      </el-popover>

      <!-- 用户信息区 -->
      <el-dropdown
        class="user-dropdown"
        trigger="click"
        @command="handleUserCommand"
      >
        <div class="user-info" :class="{ collapsed: isCollapse }">
          <img :src="userStore.avatar" class="user-avatar" />
          <span v-if="!isCollapse" class="user-name">{{ userStore.nickname }}</span>
          <el-icon v-if="!isCollapse" class="dropdown-icon"><caret-bottom /></el-icon>
        </div>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item v-if="showLanguageSwitch" command="language">
              <svg-icon :icon-class="solarMenuIcon('global')" class="menu-route-icon" />
              <span>切换语言</span>
            </el-dropdown-item>
            <el-dropdown-item v-if="!isDynamicTenant" command="profile">
              <svg-icon :icon-class="solarMenuIcon('user-rounded')" class="menu-route-icon" />
              <span>个人中心</span>
            </el-dropdown-item>
            <el-dropdown-item v-if="settingsStore.showSettings" command="settings">
              <svg-icon :icon-class="solarMenuIcon('settings-minimalistic')" class="menu-route-icon" />
              <span>布局设置</span>
            </el-dropdown-item>
            <el-dropdown-item divided command="logout">
              <svg-icon :icon-class="solarMenuIcon('logout')" class="menu-route-icon" />
              <span>退出登录</span>
            </el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>
  </div>
</template>

<script setup lang="ts">
import Logo from './Logo.vue';
import SidebarItem from './SidebarItem.vue';
import variables from '@/assets/styles/variables.module.scss';
import { useAppStore } from '@/store/modules/app';
import { useSettingsStore } from '@/store/modules/settings';
import { usePermissionStore } from '@/store/modules/permission';
import { useUserStore } from '@/store/modules/user';
import { useDynamicTenantStore } from '@/store/modules/dynamicTenant';
import { useAppStore as useAppStoreForLang } from '@/store/modules/app';
import { ElMessageBox } from 'element-plus';
import type { ElMessageBoxOptions } from 'element-plus';
import { RouteRecordRaw } from 'vue-router';
import { useI18n } from 'vue-i18n';
import { getTenantList } from '@/api/login';
import { canSwitchTenant } from '@/utils/permission';
import { projectMenu } from '@/utils/projectMenu';
import { solarMenuIcon } from '@/utils/menuIcons';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;

const route = useRoute();
const router = useRouter();
const appStore = useAppStore();
const settingsStore = useSettingsStore();
const permissionStore = usePermissionStore();
const userStore = useUserStore();
const dynamicTenantStore = useDynamicTenantStore();
const appStoreForLang = useAppStoreForLang();
const { locale } = useI18n();
const showLanguageSwitch = false;

// 租户相关
// 超管判定：兼容后端可能序列化为 string 的情况（Jackson 默认是 number，但保险点）
// 超管或持有切换权限的内部员工才显示租户切换器
const canSwitch = computed(() => canSwitchTenant());
const tenantEnabled = ref(false);
// 从 store 初始化：页面重载后下拉框能回显当前生效的动态租户
const companyName = ref<string>(dynamicTenantStore.tenantId || '');
const tenantList = ref<Array<{ tenantId: string; companyName: string; domain?: any }>>([]);
// 是否处于"切换视角"状态（即 localStorage 里有 dynamicTenantId）
const isDynamicTenant = computed(() => !!dynamicTenantStore.tenantId);

// 当前租户名称（已切换时：dynamic 对应名；未切换时：登录租户名，查不到则空）
const currentTenantName = computed(() => {
  const id = companyName.value || userStore.tenantId;
  if (!id) return '';
  const tenant = tenantList.value.find((item) => item.tenantId === id);
  return tenant ? tenant.companyName : '';
});

// 子项保留原目录的路径，不改变路由、面包屑或授权。
type SidebarRoute = RouteRecordRaw & { sidebarBasePath?: string };
const sidebarRouters = computed<SidebarRoute[]>(() => {
  const routes = permissionStore.getSidebarRoutes();
  const groups = routes.filter((r) => !r.hidden && projectMenu.directories.some((dir) => dir.path === r.path));
  const [first, second] = groups;
  if (!first) return routes;

  const children = groups.flatMap((group) =>
    (group.children ?? []).map((child) => ({
      ...child,
      path: `${group.path}/${child.path}`,
      meta: `${group.path}/${child.path}` === projectMenu.config.path ? { ...child.meta, title: projectMenu.config.title } : child.meta
    }))
  );
  const project: SidebarRoute = {
    path: first.path,
    sidebarBasePath: '',
    meta: { ...first.meta, title: projectMenu.title },
    alwaysShow: true,
    children
  };
  return routes.filter((r) => r !== second).map((r) => (r === first ? project : r));
});
const showLogo = computed(() => settingsStore.sidebarLogo);
const sideTheme = computed(() => settingsStore.sideTheme);
const theme = 'var(--el-color-primary)';
const isCollapse = computed(() => !appStore.sidebar.opened);

const activeMenu = computed(() => {
  const { meta, path } = route;
  // if set path, the sidebar will highlight the path you set
  if (meta.activeMenu) {
    return meta.activeMenu;
  }
  return path;
});

const bgColor = computed(() => (sideTheme.value === 'theme-dark' ? variables.menuBackground : variables.menuLightBackground));
const textColor = computed(() => (sideTheme.value === 'theme-dark' ? variables.menuColor : variables.menuLightColor));

// 租户切换：写 store（持久化到 localStorage，axios 拦截器负责每次请求携带 header）
const dynamicTenantEvent = (tenantId: string) => {
  if (!tenantId) return;
  dynamicTenantStore.setTenant(tenantId);
  // 整页重载，确保菜单/路由表按新租户重新拉取
  window.location.href = '/';
};

const dynamicClearEvent = () => {
  dynamicTenantStore.clearTenant();
  window.location.href = '/';
};

// 初始化租户列表
const initTenantList = async () => {
  const { data } = await getTenantList(true);
  tenantEnabled.value = data.tenantEnabled === undefined ? true : data.tenantEnabled;
  if (tenantEnabled.value) {
    tenantList.value = data.voList;
  }
};

// 用户菜单操作

const handleUserCommand = (command: string) => {
  switch (command) {
    case 'language':
      // 切换语言
      toggleLanguage();
      break;
    case 'profile':
      router.push('/user/profile');
      break;
    case 'settings':
      // 触发设置面板
      emit('setLayout');
      break;
    case 'logout':
      logout();
      break;
  }
};

const toggleLanguage = () => {
  const currentLang = appStoreForLang.language;
  const newLang = currentLang === 'zh_CN' ? 'en_US' : 'zh_CN';
  locale.value = newLang;
  appStoreForLang.changeLanguage(newLang);

  const message: any = {
    zh_CN: '切换语言成功！',
    en_US: 'Switch Language Successful!'
  };
  ElMessage.success(message[newLang] || '切换语言成功！');
};

const logout = async () => {
  await ElMessageBox.confirm('确定注销并退出系统吗？', '提示', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning'
  } as ElMessageBoxOptions);
  userStore.logout().then(() => {
    router.replace({
      path: '/login',
      query: {
        redirect: encodeURIComponent(router.currentRoute.value.fullPath || '/')
      }
    });
    proxy?.$tab.closeAllPage();
  });
};

// 发出设置事件
const emit = defineEmits(['setLayout']);

// 组件挂载时初始化租户列表
// 仅超管需要：/auth/tenant/list 后端限定 X-Tenant-Code=root，非 root 子域/非超管调用会 403
onMounted(() => {
  if (canSwitch.value) initTenantList();
});
</script>

<style lang="scss" scoped>
.sidebar-wrapper {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.menu-scrollbar {
  flex: 1;
  overflow: hidden;
}

.sidebar-bottom {
  // No-Line rule: use elevation instead of border
  box-shadow: var(--elev-1);
  padding: 0;
  background: var(--surface-container-low);

  .tenant-badge {
    display: flex;
    align-items: center;
    gap: 10px;
    padding: 10px 20px;
    cursor: pointer;
    transition: background-color 0.2s ease;
    min-height: 48px;
    box-sizing: border-box;
    color: var(--text-primary);

    &:hover {
      background: var(--surface-container);
    }

    &.collapsed {
      justify-content: center;
      padding: 10px 12px;
    }

    &.is-dynamic {
      background: var(--el-color-primary-light-9);

      .tenant-badge__icon {
        color: var(--color-primary);
      }

      .tenant-badge__label {
        color: var(--el-color-primary);
      }

      .tenant-badge__name {
        color: var(--el-color-primary);
        font-weight: 600;
      }

      &:hover {
        background: var(--el-color-primary-light-8);
      }
    }

    .tenant-badge__icon {
      width: 18px;
      height: 18px;
      font-size: 18px;
      flex-shrink: 0;
      color: var(--menu-icon-color);
    }

    .tenant-badge__text {
      flex: 1;
      min-width: 0;
      display: flex;
      flex-direction: column;
      line-height: 1.2;
    }

    .tenant-badge__label {
      font-size: 11px;
      color: var(--text-muted, #999);
      letter-spacing: 0.2px;
    }

    .tenant-badge__name {
      font-size: 13px;
      color: var(--text-primary);
      font-weight: 500;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }

    .tenant-badge__arrow {
      color: var(--text-muted);
      font-size: 12px;
      flex-shrink: 0;
    }
  }

  .user-info {
    display: flex;
    align-items: center;
    padding: 12px 20px;
    cursor: pointer;
    transition: background-color 0.3s;
    min-height: 56px; // 与菜单项高度一致
    box-sizing: border-box;

    &:hover {
      background: var(--surface-container);
    }

    &.collapsed {
      justify-content: center;
      padding: 12px;

      .user-avatar {
        margin-right: 0;
      }
    }

    .user-avatar {
      width: 24px;
      height: 24px;
      border-radius: 50%;
      margin-right: 12px;
      flex-shrink: 0;
    }

    .user-name {
      flex: 1;
      color: var(--text-primary);
      font-size: 14px;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }

    .dropdown-icon {
      color: var(--text-secondary);
      font-size: 12px;
      margin-left: 4px;
    }
  }

  .user-dropdown {
    width: 100%;

    :deep(.el-dropdown-menu) {
      width: 210px; // 与侧边栏宽度一致
      min-width: 210px;

      .el-dropdown-item {
        color: var(--text-primary);

        span {
          color: inherit;
        }
      }
    }
  }
}

// 浅色主题样式
:deep(.theme-light) {
  .sidebar-bottom {
    box-shadow: var(--elev-1);
    background: var(--surface-container-low);

    .user-info {
      &:hover {
        background: var(--surface-container);
      }

      .user-name {
        color: var(--text-primary);
      }

      .dropdown-icon {
        color: var(--text-secondary);
      }
    }
  }
}
</style>

<style lang="scss">
// 非 scoped：el-popover 内容渲染到 body，需要全局样式
.tenant-switcher-popover {
  padding: 12px !important;

  .tenant-switcher {
    display: flex;
    flex-direction: column;
    gap: 10px;

    &__title {
      font-size: 13px;
      font-weight: 600;
      color: var(--text-primary);
    }

    &__hint {
      font-size: 12px;
      color: var(--text-secondary);
      padding: 6px 8px;
      background: var(--el-color-primary-light-9);
      border-radius: 4px;

      b {
        color: var(--el-color-primary);
      }
    }

    &__select {
      width: 100%;
    }

    &__reset {
      align-self: flex-start;
      display: inline-flex;
      align-items: center;
      gap: 4px;
    }
  }
}
</style>
