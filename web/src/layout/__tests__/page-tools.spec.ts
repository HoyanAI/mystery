import { beforeEach, describe, expect, it, vi } from 'vitest';
import { mount } from '@vue/test-utils';
import * as Vue from 'vue';
import Layout from '../index.vue';

const mocks = vi.hoisted(() => ({ toggle: vi.fn(), settings: { theme: '#123456', tagsView: false } }));
vi.mock('@/store/modules/app', () => ({ useAppStore: () => ({ sidebar: { hide: false, opened: true }, device: 'desktop', toggleDevice: vi.fn() }) }));
vi.mock('@/store/modules/settings', () => ({ useSettingsStore: () => mocks.settings }));
vi.mock('@/utils/sse', () => ({ initSSE: vi.fn() }));
vi.mock('@/views/gs/review/components/ReviewReturnNotice.vue', () => ({ default: { template: '<span />' } }));
vi.mock('@/layout/components/Sidebar/index.vue', () => ({ default: { template: '<aside />' } }));
vi.mock('@/layout/components', () => ({
  AppMain: { template: '<main>QA content</main>' },
  Settings: { template: '<div />' },
  TagsView: { template: '<div data-test="tags">Tags</div>' }
}));
vi.mock('@/components/Breadcrumb/index.vue', () => ({ default: { template: '<nav aria-label="Breadcrumb">QA page</nav>' } }));
vi.mock('@vueuse/core', () => ({ useFullscreen: () => ({ isFullscreen: { value: false }, toggle: mocks.toggle }) }));

beforeEach(() => {
  for (const name of ['ref', 'computed', 'watchEffect', 'onMounted'] as const) vi.stubGlobal(name, Vue[name]);
  vi.stubGlobal('useWindowSize', () => ({ width: Vue.ref(1440) }));
  mocks.toggle.mockClear();
});

describe('layout page tools', () => {
  it.each([false, true])('keeps breadcrumbs and fullscreen usable with tagsView=%s', async tags => {
    mocks.settings.tagsView = tags;
    const wrapper = mount(Layout, {
      global: { mocks: { $t: (key: string) => key }, stubs: { SvgIcon: true } }
    });
    expect(wrapper.find('nav[aria-label="Breadcrumb"]').exists()).toBe(true);
    expect(wrapper.find('[data-test="tags"]').exists()).toBe(tags);
    await wrapper.find('button[aria-label="navbar.full"]').trigger('click');
    expect(mocks.toggle).toHaveBeenCalledOnce();
    wrapper.unmount();
  });
});
