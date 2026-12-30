import { describe, expect, it } from 'vitest';
import type { RouteRecordRaw } from 'vue-router';
import { joinMenuPath, resolveMenuIcon, solarMenuIcon, withMenuPresentation } from '../menuIcons';

const component = { template: '<div />' };
const localAssets = new Set(Object.keys(import.meta.glob('/src/assets/icons/svg/solar-*-bold-duotone.svg')).map((path) => path.split('/').pop()));

describe('Solar 菜单图标', () => {
  it('父目录与同名子菜单按业务区分', () => {
    expect(resolveMenuIcon('/tenant')).toBe(solarMenuIcon('buildings-2'));
    expect(resolveMenuIcon('/tenant/tenant')).toBe(solarMenuIcon('buildings-3'));
    expect(resolveMenuIcon('/gs-visitor')).toBe(solarMenuIcon('user-id'));
    expect(resolveMenuIcon('/gs-visitor/visitor')).toBe(solarMenuIcon('user-hand-up'));
    expect(resolveMenuIcon('/gs-questionnaire')).toBe(solarMenuIcon('folder-open'));
    expect(resolveMenuIcon('/gs-round')).toBe(solarMenuIcon('folder-open'));
  });

  it('业务入口具有对应的不同图标，且图标资源存在', () => {
    const routes = [
      '/gs-visitor/examGlobal',
      '/gs-visitor/blacklist',
      '/gs-store/store',
      '/gs-questionnaire/project',
      '/gs-questionnaire/questionnaire',
      '/gs-round/round',
      '/gs-round/task',
      '/gs-round/config',
      '/gs-round/dispatch',
      '/gs-round/mail',
      '/gs-review/workbench',
      '/gs-review/qc',
      '/gs-portal/report',
      '/gs-portal/summary',
      '/gs-portal/appeal',
      '/gs-settlement/item',
      '/gs-settlement/batch'
    ];
    const icons = routes.map((path) => resolveMenuIcon(path));
    expect(new Set(icons).size).toBe(routes.length);
    for (const icon of icons) {
      expect(icon).not.toBe(solarMenuIcon('file'));
      expect(localAssets.has(icon + '.svg')).toBe(true);
    }
  });

  it('新的自选图标有效，未知菜单仍使用 Solar', () => {
    const custom = solarMenuIcon('shop');
    expect(resolveMenuIcon('/system/user', custom)).toBe(custom);
    expect(resolveMenuIcon('/custom', 'chart')).toBe(solarMenuIcon('chart-square'));
    expect(resolveMenuIcon('/custom', '#', true)).toBe(solarMenuIcon('folder'));
    expect(resolveMenuIcon('/custom', 'unknown')).toBe(solarMenuIcon('file'));
  });

  it('相对、绝对及外链地址的图标选择互不干扰', () => {
    expect(joinMenuPath('/system/log', 'operlog')).toBe('/system/log/operlog');
    expect(joinMenuPath('/system', '/monitor/online')).toBe('/monitor/online');
    expect(joinMenuPath('/', 'index')).toBe('/index');
    expect(joinMenuPath('/system', 'https://example.com/menu')).toBe('https://example.com/menu');
  });

  it('普通菜单只调整图标，保留路由路径、权限、隐藏状态与其它元数据', () => {
    const original: RouteRecordRaw[] = [
      {
        path: '/system',
        component,
        alwaysShow: true,
        meta: { title: '系统管理', icon: 'system' },
        children: [
          {
            path: 'log',
            component,
            meta: { title: '日志管理', icon: 'log' },
            children: [
              {
                path: 'operlog',
                name: 'Operlog500',
                component,
                hidden: false,
                permissions: ['monitor:operlog:list'],
                query: '{"type":"all"}',
                meta: { title: '操作日志', icon: 'form', noCache: true }
              },
              { path: 'logininfor', component, hidden: true, meta: { title: '登录日志', icon: 'form' } }
            ]
          }
        ]
      }
    ];
    const converted = withMenuPresentation(original);
    const originalChild = original[0].children![0].children![0];
    const convertedChild = converted[0].children![0].children![0];
    expect(originalChild.meta?.icon).toBe('form');
    expect(convertedChild).toEqual({ ...originalChild, meta: { ...originalChild.meta, icon: solarMenuIcon('clipboard-list') } });
    expect(converted[0].children![0].children![1].hidden).toBe(true);
  });
});

describe('后台菜单显示', () => {
  it('只隐藏指定完整路径，保留路由、权限和其他分组的同名菜单', () => {
    const children = ['menu', 'dict', 'config', 'notice', 'oss', 'user'].map((path) => ({
      path,
      component,
      hidden: false,
      permissions: [`system:${path}:list`]
    }));
    const [system, monitor, round] = withMenuPresentation([
      { path: '/system', component, children },
      { path: '/monitor', component, children: [{ path: 'cache', component }, { path: 'online', component }] },
      { path: '/gs-round', component, children: [{ path: 'config', component }] }
    ]);
    expect(system.children).toEqual(children.map((child) => ({ ...child, hidden: child.path !== 'user' })));
    expect(children.every((child) => !child.hidden)).toBe(true);
    expect(monitor.children).toEqual([{ path: 'cache', component, hidden: true }, { path: 'online', component }]);
    expect(system.hidden).toBeFalsy();
    expect(monitor.hidden).toBeFalsy();
    expect(round.children![0].hidden).toBeFalsy();
  });

  it('文件管理只对平台超管保留入口，仍尊重后端隐藏设置', () => {
    const file = { path: 'oss', component, hidden: false, permissions: ['system:oss:list'] };
    const system = { path: '/system', component, children: [file] };
    for (const role of ['am', 'admin']) {
      const [menu] = withMenuPresentation([system], [role]);
      expect(menu.hidden).toBe(true);
      expect(menu.children).toEqual([{ ...file, hidden: true }]);
    }
    expect(withMenuPresentation([system], ['superadmin'])).toEqual([system]);
    const hidden = { ...system, children: [{ ...file, hidden: true }] };
    expect(withMenuPresentation([hidden], ['superadmin'])).toEqual([hidden]);
  });

  it('仅有缓存监控权限时隐藏空目录，仍保留其子路由', () => {
    const [monitor] = withMenuPresentation([{ path: '/monitor', component, alwaysShow: true, children: [{ path: 'cache', component }] }]);
    expect(monitor.hidden).toBe(true);
    expect(monitor.children).toEqual([{ path: 'cache', component, hidden: true }]);
  });
});
