import { describe, it, expect } from 'vitest';
import { batchConfirmText, batchTotals, formatAmount, splitReasons, sumAmounts, validateCompensationAmount, validateReason } from '../settlement';

describe('formatAmount', () => {
  it('两位小数', () => {
    expect(formatAmount(12)).toBe('12.00');
    expect(formatAmount('3.5')).toBe('3.50');
  });
  it('空值', () => {
    expect(formatAmount(null)).toBe('—');
    expect(formatAmount(undefined)).toBe('—');
    expect(formatAmount('abc')).toBe('—');
  });
});

describe('sumAmounts / batchTotals', () => {
  it('避免浮点误差', () => {
    expect(sumAmounts(['0.1', 0.2])).toBe(0.3);
  });
  it('忽略无效值', () => {
    expect(sumAmounts([1, null, 'x', '2.5'])).toBe(3.5);
  });
  it('合计行', () => {
    const t = batchTotals([
      { itemCount: 2, taskAmount: '100.10', compensationAmount: 0, total: '100.10' },
      { itemCount: 1, taskAmount: 0, compensationAmount: '50.20', total: '50.20' }
    ]);
    expect(t).toEqual({ itemCount: 3, taskAmount: 100.1, compensationAmount: 50.2, total: 150.3 });
  });
});

describe('validateCompensationAmount', () => {
  it('边界', () => {
    expect(validateCompensationAmount(0.01)).toBe('');
    expect(validateCompensationAmount(10000)).toBe('');
    expect(validateCompensationAmount(0)).toContain('0.01');
    expect(validateCompensationAmount(10000.01)).toContain('10000');
  });
  it('小数位与空值', () => {
    expect(validateCompensationAmount(1.005)).toContain('两位');
    expect(validateCompensationAmount(undefined)).toBe('请输入金额');
  });
});

describe('validateReason', () => {
  it('必填与长度', () => {
    expect(validateReason('  ')).not.toBe('');
    expect(validateReason('a'.repeat(200))).toBe('');
    expect(validateReason('a'.repeat(201))).toContain('200');
  });
});

describe('splitReasons', () => {
  it('按换行拆分并去空行', () => {
    expect(splitReasons('a\r\n\n b \nc')).toEqual(['a', 'b', 'c']);
    expect(splitReasons(undefined)).toEqual([]);
  });
});

describe('batchConfirmText', () => {
  it('含数量金额', () => {
    expect(batchConfirmText(3, 10, 'R1')).toContain('3 条');
    expect(batchConfirmText(3, 10)).toContain('全部');
    expect(batchConfirmText(3, 10, undefined, 2)).toContain('2 位访问员');
    expect(batchConfirmText(3, 10)).toContain('10.00');
  });
});
