import { describe, it, expect, beforeEach, afterEach } from 'vitest';
import { resolveTenantCode } from '../tenant';

/**
 * 在 jsdom 下 window.location 不可直接 assign 到新的对象，
 * 但可以通过 Object.defineProperty 覆盖整个 location，或者替换为 URL。
 * 这里用 delete + 重新 defineProperty 的方式，每个 case 独立还原。
 */
function setHostname(hostname: string) {
  // jsdom 允许用 defineProperty 覆盖 location
  const url = `http://${hostname}/`;
  Object.defineProperty(window, 'location', {
    configurable: true,
    writable: true,
    value: new URL(url) as unknown as Location
  });
}

describe('resolveTenantCode', () => {
  const originalLocation = window.location;

  beforeEach(() => {
    localStorage.clear();
  });

  afterEach(() => {
    // 还原 location，避免影响后续用例
    Object.defineProperty(window, 'location', {
      configurable: true,
      writable: true,
      value: originalLocation
    });
  });

  it('parses admin-acme.sparkone.com → acme', () => {
    setHostname('admin-acme.sparkone.com');
    expect(resolveTenantCode()).toBe('acme');
  });

  it('parses admin-acme.lvh.me → acme', () => {
    setHostname('admin-acme.lvh.me');
    expect(resolveTenantCode()).toBe('acme');
  });

  it('falls back to localStorage override on localhost', () => {
    setHostname('localhost');
    localStorage.setItem('tenantCodeOverride', 'beta');
    expect(resolveTenantCode()).toBe('beta');
  });

  it('defaults to root on 127.0.0.1 without override', () => {
    setHostname('127.0.0.1');
    expect(resolveTenantCode()).toBe('root');
  });
});
