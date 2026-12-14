import { describe, expect, it } from 'vitest';
import type { AuditStep } from '@/api/gs/config/types';
import { MAX_STEPS, moveStep, normalizeSteps, nextStepKey, removeStep, validateAuditSteps } from '../auditSteps';

const defaults = (): AuditStep[] => [
  { key: 'ck', name: 'CK 评分', passTo: 'qc', returnTo: ['visitor'] },
  { key: 'qc', name: 'QC 终审', passTo: 'release', returnTo: ['visitor', 'ck'] }
];

describe('validateAuditSteps', () => {
  it('默认两步通过', () => {
    expect(validateAuditSteps(defaults())).toEqual([]);
  });
  it('空列表不通过', () => {
    expect(validateAuditSteps([])).toHaveLength(1);
  });
  it('key 重复、为空、保留字', () => {
    const s = defaults();
    s[1].key = 'ck';
    expect(validateAuditSteps(s).join()).toContain('重复');
    s[1].key = ' ';
    expect(validateAuditSteps(s).join()).toContain('不能为空');
    s[1].key = 'release';
    expect(validateAuditSteps(s).join()).toContain('保留字');
  });
  it('key 格式、名称长度、步骤上限', () => {
    const s = defaults();
    s[0].key = 'a b';
    s[0].passTo = 'qc';
    expect(validateAuditSteps(s).join()).toContain('字母');
    s[0].key = 'k'.repeat(33);
    expect(validateAuditSteps(s).join()).toContain('字母');
    s[0].key = 'ck';
    s[0].name = '名'.repeat(51);
    expect(validateAuditSteps(s).join()).toContain('不能超过 50');
    const many = Array.from({ length: MAX_STEPS + 1 }, (_, i) => ({ key: 's' + i, name: 'n', passTo: 'release', returnTo: [] }));
    expect(validateAuditSteps(many).join()).toContain('最多');
  });
  it('提交前 trim', () => {
    const s = normalizeSteps([{ key: ' ck ', name: ' CK ', passTo: ' release', returnTo: [' visitor '] }]);
    expect(s[0]).toEqual({ key: 'ck', name: 'CK', passTo: 'release', returnTo: ['visitor'] });
    expect(validateAuditSteps(s)).toEqual([]);
  });
  it('去向不存在', () => {
    const s = defaults();
    s[0].passTo = 'nope';
    expect(validateAuditSteps(s).join()).toContain('通过后去向不存在');
    s[0].passTo = 'qc';
    s[1].returnTo = ['ghost'];
    expect(validateAuditSteps(s).join()).toContain('退回去向不存在');
  });
  it('通过去向成环', () => {
    const s = defaults();
    s[1].passTo = 'ck';
    expect(validateAuditSteps(s).join()).toContain('成环');
  });
  it('通过去向指向自己', () => {
    const s = defaults();
    s[0].passTo = 'ck';
    expect(validateAuditSteps(s).join()).toContain('不能是自己');
  });
  it('退回可以回到前序步骤，不算成环', () => {
    expect(validateAuditSteps(defaults())).toEqual([]);
  });
});

describe('步骤编辑', () => {
  it('删除步骤后修复引用', () => {
    const s = removeStep(defaults(), 1);
    expect(s).toEqual([{ key: 'ck', name: 'CK 评分', passTo: 'release', returnTo: ['visitor'] }]);
    expect(validateAuditSteps(s)).toEqual([]);
  });
  it('交换顺序后通过去向仍有效', () => {
    const s = moveStep(defaults(), 0, 1);
    expect(s.map((x) => x.key)).toEqual(['qc', 'ck']);
    expect(validateAuditSteps(s)).toEqual([]);
  });
  it('生成不重复 key', () => {
    expect(nextStepKey([{ key: 'step3', name: 'a', passTo: 'release', returnTo: [] }, ...defaults()])).toBe('step4');
  });
});
