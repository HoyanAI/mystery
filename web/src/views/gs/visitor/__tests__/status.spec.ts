import { describe, expect, it } from 'vitest';
import { ACCOUNT_STATUS, AUTH_STATUS, isIdCard, maskIdCard, statusMeta, toOptions } from '../status';

describe('visitor status', () => {
  it('maps known and unknown values', () => {
    expect(statusMeta(AUTH_STATUS, 'pending').label).toBe('待审核');
    expect(statusMeta(ACCOUNT_STATUS, '2').type).toBe('danger');
    expect(statusMeta(ACCOUNT_STATUS, 'x').label).toBe('x');
    expect(statusMeta(ACCOUNT_STATUS, undefined).label).toBe('-');
  });
  it('builds options', () => {
    expect(toOptions(AUTH_STATUS)).toHaveLength(4);
  });
  it('validates id card fully', () => {
    expect(isIdCard('11010519491231002X')).toBe(true);
    expect(isIdCard('11010519491231002x')).toBe(true);
    expect(isIdCard('110105194912310021')).toBe(false); // 校验位错
    expect(isIdCard('110105194913310027')).toBe(false); // 月份非法
    expect(isIdCard('110105194902300029')).toBe(false); // 日期非法
    expect(isIdCard('1101051949123100')).toBe(false);
  });
  it('masks the middle without changing the original length', () => {
    expect(maskIdCard('310123456789001234')).toBe('310***********1234');
    expect(maskIdCard('11010519491231002X')).toBe('110***********002X');
    expect(maskIdCard('123')).toBe('***');
    expect(maskIdCard(undefined)).toBe('-');
  });
});
