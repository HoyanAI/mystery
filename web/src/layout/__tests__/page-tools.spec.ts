import { beforeEach, describe, expect, it, vi } from 'vitest';
import { mount } from '@vue/test-utils';
import * as Vue from 'vue';
import Layout from '../index.vue';

const mocks = vi.hoisted(() => ({
  toggle: vi.fn(),
  settings: { theme: '#123456', tagsView: false },
  state: undefined as any,
  route: undefined as any
}));
vi.mock('@/store/modules/app', () => ({ useAppStore: () => mocks.state }));
vi.mock('@/store/modules/settings', () => ({ useSettingsStore: () => mocks.settings }));
vi.mock('@/utils/sse', () => ({ initSSE: vi.fn() }));
vi.mock('@/layout/components/Sidebar/index.vue', () => ({ default: { template: '<aside />' } }));
vi.mock('@/layout/components', () => ({
  AppMain: { template: '<main>QA content</main>' },
  Settings: { template: '<div />' },
  TagsView: { template: '<div data-test="tags">Tags</div>' }
}));
vi.mock('@/components/Breadcrumb/index.vue', () => ({ default: { template: '<nav aria-label="Breadcrumb">QA page</nav>' } }));
vi.mock('@vueuse/core', () => ({ useFullscreen: () => ({ isFullscreen: { value: false }, toggle: mocks.toggle }) }));

beforeEach(() => {
  for (const name of ['ref', 'computed', 'watch', 'onMounted'] as const) vi.stubGlobal(name, Vue[name]);
  mocks.state = Vue.reactive({
    sidebar: { hide: false, opened: true },
    device: 'desktop',
    toggleDevice: (device: string) => {
      mocks.state.device = device;
    },
    closeSideBar: () => {
      mocks.state.sidebar.opened = false;
    },
    toggleSideBar: () => {
      mocks.state.sidebar.opened = !mocks.state.sidebar.opened;
    }
  });
  mocks.route = Vue.reactive({ fullPath: '/index' });
  vi.stubGlobal('useRoute', () => mocks.route);
  vi.stubGlobal('useWindowSize', () => ({ width: Vue.ref(1440) }));
  mocks.toggle.mockClear();
});

describe('layout page tools', () => {
  it.each([false, true])('shows only one navigation path and keeps fullscreen usable with tagsView=%s', async (tags) => {
    mocks.settings.tagsView = tags;
    const wrapper = mount(Layout, {
      global: { mocks: { $t: (key: string) => key }, stubs: { SvgIcon: true, ElIcon: true } }
    });
    const pageTools = wrapper.get('.page-tools');
    expect(pageTools.find('nav[aria-label="Breadcrumb"]').exists()).toBe(!tags);
    expect(pageTools.findAll('button')).toHaveLength(1);
    expect(pageTools.find('[data-test="tags"]').exists()).toBe(tags);
    await pageTools.get('button[aria-label="navbar.full"]').trigger('click');
    expect(mocks.toggle).toHaveBeenCalledOnce();
    wrapper.unmount();
  });

  it('reopens the mobile menu at the boundary and closes it on backdrop or navigation', async () => {
    const width = Vue.ref(992);
    vi.stubGlobal('useWindowSize', () => ({ width }));
    const wrapper = mount(Layout, {
      global: { mocks: { $t: (key: string) => key }, stubs: { SvgIcon: true, ElIcon: true } }
    });
    const button = wrapper.get('.menu-toggle');
    expect(button.attributes('aria-expanded')).toBe('false');
    await button.trigger('click');
    expect(button.attributes('aria-expanded')).toBe('true');
    expect(wrapper.find('.drawer-bg').exists()).toBe(true);
    width.value = 853;
    await Vue.nextTick();
    expect(button.attributes('aria-expanded')).toBe('true');
    await wrapper.get('.drawer-bg').trigger('click');
    expect(button.attributes('aria-expanded')).toBe('false');
    await button.trigger('click');
    mocks.route.fullPath = '/gs/store';
    await Vue.nextTick();
    expect(button.attributes('aria-expanded')).toBe('false');
    width.value = 993;
    await Vue.nextTick();
    expect(wrapper.find('.menu-toggle').exists()).toBe(false);
    wrapper.unmount();
  });
});
