import { describe, expect, it, vi } from 'vitest';
import { mount } from '@vue/test-utils';
import { ElScrollbar } from 'element-plus/es/components/scrollbar/index';
import { computed, ref } from 'vue';
import { RouteLocationNormalized } from 'vue-router';
import ScrollPane from '../components/TagsView/ScrollPane.vue';

describe('tag scroll pane', () => {
  it('reveals a selected tag by path and supports both wheel directions', async () => {
    vi.stubGlobal('ref', ref);
    vi.stubGlobal('computed', computed);
    const wrapper = mount(ScrollPane, {
      global: { components: { ElScrollbar } },
      slots: {
        default: `<a class="tags-view-item" data-path="/one">One</a>
          <a class="tags-view-item" data-path="/two">Two</a>
          <a class="tags-view-item" data-path="/three">Three</a>`
      }
    });
    const viewport = wrapper.get('.el-scrollbar__wrap').element as HTMLDivElement;
    const tag = wrapper.get('[data-path="/two"]').element;
    const paneBounds = { left: 0, right: 100 } as DOMRect;
    vi.spyOn(viewport, 'getBoundingClientRect').mockReturnValue(paneBounds);
    vi.spyOn(tag, 'getBoundingClientRect').mockReturnValue({ left: 80, right: 150 } as DOMRect);

    wrapper.vm.moveToTarget({ path: '/two' } as RouteLocationNormalized);
    expect(viewport.scrollLeft).toBe(50);
    wrapper.vm.moveToTarget({ path: '/missing' } as RouteLocationNormalized);
    expect(viewport.scrollLeft).toBe(50);

    await wrapper.trigger('wheel', { deltaX: 30, deltaY: 0 });
    expect(viewport.scrollLeft).toBe(80);
    await wrapper.trigger('wheel', { deltaX: 0, deltaY: -20 });
    expect(viewport.scrollLeft).toBe(60);

    wrapper.unmount();
    vi.unstubAllGlobals();
  });
});
