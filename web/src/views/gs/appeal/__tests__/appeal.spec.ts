import { describe, it, expect } from 'vitest';
import type { AppealQuestion } from '@/api/gs/appeal/types';
import { availableActions, noteRequired, collectItems, initAppealEdit, scoreDiff, statusMeta, stepIndex, validateAdjust, validateContent, validateJudged } from '../appeal';

const q = (o: Partial<AppealQuestion>): AppealQuestion => ({ questionKey: 'q1', moduleKey: 'm', title: 'T', kind: 'single', scoreSource: 'ai', maxScore: 5, judged: 3, judgeEditable: true, ...o });
const all = () => true;

describe('statusMeta / stepIndex', () => {
  it('状态文字', () => {
    expect(statusMeta('pending_am').label).toBe('待 AM 裁定');
    expect(statusMeta('x').label).toBe('x');
  });
  it('步骤', () => {
    expect(stepIndex('submitted')).toBe(0);
    expect(stepIndex('adjusted')).toBe(3);
    expect(stepIndex('closed')).toBe(4);
  });
});

describe('availableActions', () => {
  const only = (...p: string[]) => (x: string) => p.includes(x);
  it('actions 与权限同时满足', () => {
    expect(availableActions(['withdraw'], only('gs:appeal:submit'))).toEqual(['withdraw']);
    expect(availableActions(['withdraw'], only('gs:appeal:check'))).toEqual([]);
    expect(availableActions(['reject', 'adjust', 'close'], only('gs:appeal:decide'))).toEqual(['reject', 'adjust']);
    expect(availableActions(['accept', 'close'], only('gs:appeal:check', 'gs:appeal:close'))).toEqual(['accept', 'close']);
  });
  it('空与未知', () => {
    expect(availableActions(undefined, all)).toEqual([]);
    expect(availableActions(['foo'], all)).toEqual([]);
  });
  it('备注必填', () => {
    expect(noteRequired('check')).toBe(false);
    expect(noteRequired('reject')).toBe(true);
  });
});

describe('清空答案', () => {
  it('空值不算改动，多选 null 初始化为空数组', () => {
    const b = q({ questionKey: 'b', kind: 'multi', scoreSource: 'visitor', judgeEditable: false, valueEditable: true, answer: null });
    const e = initAppealEdit(b);
    expect(e.value).toEqual([]);
    e.dirty = true;
    expect(collectItems([b], { b: e })).toEqual([]);
    const c = q({ questionKey: 'c', scoreSource: 'visitor', judgeEditable: false, valueEditable: true, answer: 'x' });
    const e2 = initAppealEdit(c);
    e2.value = '';
    e2.dirty = true;
    expect(collectItems([c], { c: e2 })).toEqual([]);
  });
});

describe('validateContent', () => {
  it('必填与长度', () => {
    expect(validateContent('  ')).not.toBe('');
    expect(validateContent('a'.repeat(2001))).not.toBe('');
    expect(validateContent('ok')).toBe('');
  });
});

describe('validateJudged / scoreDiff', () => {
  it('范围与小数', () => {
    expect(validateJudged(6, 5)).toContain('不能超过');
    expect(validateJudged(-1, 5)).not.toBe('');
    expect(validateJudged(1.234, 5)).toContain('2 位');
    expect(validateJudged(2.5, 5)).toBe('');
  });
  it('对比', () => {
    expect(scoreDiff(3, 4)).toBe(1);
    expect(scoreDiff('3', '2')).toBe(-1);
    expect(scoreDiff(3, 3)).toBe(0);
    expect(scoreDiff(null, 3)).toBe(0);
  });
});

describe('collectItems / validateAdjust', () => {
  it('只收集改动的题', () => {
    const a = q({ questionKey: 'a' });
    const b = q({ questionKey: 'b', scoreSource: 'visitor', judgeEditable: false, valueEditable: true, answer: 'x' });
    const c = q({ questionKey: 'c' });
    const edits = { a: initAppealEdit(a), b: initAppealEdit(b), c: initAppealEdit(c) };
    expect(edits.a.judged).toBe(3);
    expect(collectItems([a, b, c], edits)).toEqual([]);
    edits.a.judged = 4;
    edits.b.value = 'y';
    edits.b.dirty = true;
    expect(collectItems([a, b, c], edits)).toEqual([
      { questionKey: 'a', judged: 4, value: null, comment: '' },
      { questionKey: 'b', judged: null, value: 'y', comment: '' }
    ]);
  });
  it('校验顺序', () => {
    const a = q({ questionKey: 'a' });
    const edits = { a: initAppealEdit(a) };
    expect(validateAdjust([a], edits, 'n')).toBe('请至少修改一道题');
    edits.a.judged = 9;
    expect(validateAdjust([a], edits, 'n')).toContain('不能超过');
    edits.a.judged = 4;
    expect(validateAdjust([a], edits, ' ')).toBe('请填写裁定说明');
    expect(validateAdjust([a], edits, '说明')).toBe('');
  });
});
