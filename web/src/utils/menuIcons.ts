import type { RouteRecordRaw } from 'vue-router';

// 按完整路由区分重名的菜单。名称与 Solar Bold Duotone 图标库一致。
const routeIcons: Record<string, string> = {
  '/index': 'widget-2',
  '/system': 'settings-minimalistic',
  '/system/user': 'user-rounded',
  '/system/role': 'shield-user',
  '/system/menu': 'list',
  '/system/dept': 'structure',
  '/system/post': 'case',
  '/system/dict': 'book-2',
  '/system/config': 'tuning-2',
  '/system/notice': 'bell',
  '/system/log': 'history',
  '/system/log/operlog': 'clipboard-list',
  '/system/log/logininfor': 'login',
  '/system/oss': 'cloud-storage',
  '/system/client': 'smartphone',
  '/system/oss-config/index': 'server',
  '/system/role-auth/user/:roleId(\\d+)': 'user-plus',
  '/system/user-auth/role/:userId(\\d+)': 'shield-user',
  '/system/dict-data/index/:dictId(\\d+)': 'notebook',
  '/tenant': 'buildings-2',
  '/tenant/tenant': 'buildings-3',
  '/tenant/tenantPackage': 'box',
  '/tenant/tenant/tenantSso': 'link',
  '/system/tenant/sso': 'link',
  '/monitor': 'monitor',
  '/monitor/online': 'users-group-two-rounded',
  '/monitor/cache': 'database',
  '/user/profile': 'user-rounded',
  '/gs-visitor': 'user-id',
  '/gs-visitor/visitor': 'user-hand-up',
  '/gs-visitor/blacklist': 'shield-warning',
  '/gs-visitor/examGlobal': 'diploma',
  '/gs-store': 'shop-2',
  '/gs-store/store': 'shop',
  '/gs-customer': 'users-group-rounded',
  '/gs-customer/customer': 'user-check',
  '/gs-questionnaire': 'folder-open',
  '/gs-questionnaire/project': 'case-round',
  '/gs-questionnaire/questionnaire': 'document-text',
  '/gs-questionnaire/designer': 'pen-new-square',
  '/gs-round': 'folder-open',
  '/gs-round/round': 'calendar',
  '/gs-round/task': 'checklist',
  '/gs-round/config': 'settings',
  '/gs-round/dispatch': 'map-point',
  '/gs-round/mail': 'letter',
  '/gs-review': 'clipboard-check',
  '/gs-review/workbench': 'clipboard',
  '/gs-review/qc': 'shield-check',
  '/gs-portal': 'chart-square',
  '/gs-portal/report': 'file-chart',
  '/gs-portal/summary': 'chart-2',
  '/gs-portal/appeal': 'chat-round-dots',
  '/gs-settlement': 'wallet-money',
  '/gs-settlement/item': 'bill-list',
  '/gs-settlement/batch': 'card-send'
};

// 未收录的新菜单优先沿用旧图标的业务含义，再回退到同系列的文件夹或页面。
const legacyIcons: Record<string, string> = {
  dashboard: 'widget-2',
  system: 'settings-minimalistic',
  user: 'user-rounded',
  peoples: 'users-group-rounded',
  company: 'buildings-2',
  chart: 'chart-square',
  monitor: 'monitor',
  shopping: 'shop-2',
  list: 'list',
  form: 'document-text',
  edit: 'pen-new-square',
  documentation: 'file',
  tree: 'structure',
  'tree-table': 'list',
  post: 'case',
  dict: 'book-2',
  message: 'chat-round-dots',
  email: 'letter',
  money: 'wallet-money',
  checkbox: 'clipboard-check',
  guide: 'map-point',
  log: 'history',
  logininfor: 'login',
  redis: 'database',
  upload: 'cloud-storage',
  link: 'link'
};

export const solarMenuIcon = (name: string): string => `solar-${name}-bold-duotone`;

const solarAssets = new Set(
  Object.keys(import.meta.glob('/src/assets/icons/svg/solar-*-bold-duotone.svg')).map((path) => path.split('/').pop()!.replace('.svg', ''))
);

export function resolveMenuIcon(path: string, configuredIcon?: string, isDirectory = false): string {
  // 菜单管理中主动选择的新图标继续生效。
  if (configuredIcon && solarAssets.has(configuredIcon)) return configuredIcon;
  const legacy = configuredIcon && Object.hasOwn(legacyIcons, configuredIcon) ? legacyIcons[configuredIcon] : undefined;
  const name = routeIcons[path] ?? legacy;
  return solarMenuIcon(name ?? (isDirectory ? 'folder' : 'file'));
}

export function joinMenuPath(parentPath: string, path: string): string {
  if (/^(https?:|mailto:|tel:)/.test(path)) return path;
  const fullPath = path.startsWith('/') ? path : `${parentPath}/${path}`;
  return `/${fullPath}`.replace(/\/{2,}/g, '/').replace(/\/$/, '') || '/';
}

// 只隐藏后台导航入口，保留已授权的页面路由和直接访问能力。
const hiddenMenuPaths = new Set(['/system/menu', '/system/dict', '/system/config', '/system/notice', '/monitor/cache']);

export function withMenuPresentation(routes: RouteRecordRaw[], roles: readonly string[] = [], parentPath = ''): RouteRecordRaw[] {
  return routes.map((route) => {
    const path = joinMenuPath(parentPath, route.path);
    const normalized: RouteRecordRaw = { ...route };
    // 文件管理仅保留给平台超管，租户管理员（admin）也隐藏。
    if (hiddenMenuPaths.has(path) || (path === '/system/oss' && !roles.includes('superadmin'))) normalized.hidden = true;
    if (route.meta) {
      normalized.meta = { ...route.meta, icon: resolveMenuIcon(path, route.meta.icon, Boolean(route.children?.length)) };
    }
    if (route.children) {
      normalized.children = withMenuPresentation(route.children as RouteRecordRaw[], roles, path);
      // 部分角色只获授权访问上述页面，避免展示因此变空的目录。
      if (route.children.some((child) => !child.hidden) && normalized.children.every((child) => child.hidden)) {
        normalized.hidden = true;
      }
    }
    return normalized;
  });
}
