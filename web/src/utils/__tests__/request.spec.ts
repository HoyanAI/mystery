import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { AxiosAdapter } from 'axios';
import { createPinia, setActivePinia } from 'pinia';
import { useDynamicTenantStore } from '@/store/modules/dynamicTenant';
import request, { globalHeaders, isRelogin } from '../request';

vi.mock('@/utils/auth', () => ({
  getToken: () => 'test-token',
  removeToken: vi.fn()
}));
vi.mock('@/lang', () => ({ getLanguage: () => 'zh_CN' }));
vi.mock('@/router', () => ({ default: { replace: vi.fn(), currentRoute: { value: { fullPath: '/' } } } }));

describe('globalHeaders', () => {
  beforeEach(() => {
    localStorage.clear();
    setActivePinia(createPinia());
  });

  it('includes the active dynamic tenant for direct upload requests', () => {
    useDynamicTenantStore().setTenant('200001');

    expect(globalHeaders()).toMatchObject({
      'X-Tenant-Dynamic': '200001'
    });
  });
});

describe('silentError', () => {
  const showMessage = vi.fn();
  const showNotification = vi.fn();
  const confirm = vi.fn(() => Promise.reject());

  beforeEach(() => {
    setActivePinia(createPinia());
    vi.clearAllMocks();
    vi.stubGlobal('ElMessage', showMessage);
    vi.stubGlobal('ElNotification', { error: showNotification });
    vi.stubGlobal('ElMessageBox', { confirm });
  });

  afterEach(() => vi.unstubAllGlobals());

  function requestFailure(code: number, silentError?: boolean) {
    return request.get('/gs/report/attachments/1/url', {
      headers: silentError === undefined ? undefined : { silentError },
      adapter: async (config) => ({
        config,
        data: { code, msg: '报告不存在' },
        headers: {},
        request: {},
        status: 200,
        statusText: 'OK'
      })
    });
  }

  it('lets the caller display the error once when Axios normalizes the flag', async () => {
    await expect(requestFailure(500, true)).rejects.toThrow('报告不存在');
    await expect(requestFailure(403, true)).rejects.toBeInstanceOf(Error);
    expect(showMessage).not.toHaveBeenCalled();
    expect(showNotification).not.toHaveBeenCalled();
  });

  it('still shows ordinary errors and the expired-session prompt', async () => {
    await expect(requestFailure(500)).rejects.toThrow();
    expect(showMessage).toHaveBeenCalledTimes(1);
    isRelogin.show = false;
    await expect(requestFailure(401, true)).rejects.toContain('会话');
    expect(confirm).toHaveBeenCalledTimes(1);
  });

  it('leaves a transport error to the caller only for opted-in requests', async () => {
    const adapter: AxiosAdapter = async (config) => {
      throw Object.assign(new Error('Network Error'), { config });
    };
    await expect(request.get('/gs/report/attachments/1/url', { headers: { silentError: true }, adapter })).rejects.toThrow('Network Error');
    expect(showMessage).not.toHaveBeenCalled();
    await expect(request.get('/gs/report/rounds', { adapter })).rejects.toThrow('Network Error');
    expect(showMessage).toHaveBeenCalledTimes(1);
  });
});
