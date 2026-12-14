import { describe, expect, it } from 'vitest';
import { formatChanges } from '../auditFormat';

describe('formatChanges', () => {
  it('状态转中文，只列变化字段', () => {
    expect(formatChanges('{"status":"ready","finalPrice":"100"}', '{"status":"unassigned","finalPrice":"100"}')).toEqual(['状态：待执行 → 待分配']);
  });
  it('缺失一侧显示空', () => {
    expect(formatChanges(null, '{"finalPrice":"120"}')).toEqual(['最终单价：空 → 120']);
  });
  it('解析失败原样显示', () => {
    expect(formatChanges('not json', '{"a":1}')).toEqual(['not json → {"a":1}']);
  });
  it('没有变化时显示破折号', () => {
    expect(formatChanges('{"a":1}', '{"a":1}')).toEqual(['—']);
  });
});
