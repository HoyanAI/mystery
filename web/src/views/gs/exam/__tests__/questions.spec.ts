import { describe, expect, it } from 'vitest';
import type { ExamQuestion } from '@/api/gs/exam/types';
import {
  MAX_QUESTIONS, addOption, appendImported, buildWrongRows, canResetAttempt, checkQuestions, duplicateQuestion, formatRate, keepSingleAnswer,
  moveQuestion, newQuestion, nextQuestionKey, optionLetter, paperStateLabel, removeOption, splitLines, toggleAnswer, wrongRate
} from '../questions';

const q = (over: Partial<ExamQuestion> = {}): ExamQuestion => ({
  key: 'q1', kind: 'single', title: '题干', options: [{ value: 'A', label: '甲' }, { value: 'B', label: '乙' }], answer: ['A'], score: 1, analysis: '', ...over
});

describe('新建题目', () => {
  it('单选默认两个空选项，没有答案', () => {
    const n = newQuestion('single', []);
    expect(n.options.map((o) => o.value)).toEqual(['A', 'B']);
    expect(n.answer).toEqual([]);
  });
  it('判断题选项固定，默认答案为正确', () => {
    const n = newQuestion('judge', []);
    expect(n.options).toEqual([{ value: 'true', label: '正确' }, { value: 'false', label: '错误' }]);
    expect(n.answer).toEqual(['true']);
  });
  it('题目标识不与已有重复', () => {
    expect(nextQuestionKey([{ key: 'q2' }, { key: 'q1' }])).toBe('q3');
    expect(nextQuestionKey([{ key: 'q1' }, { key: 'q3' }])).toBe('q4');
  });
});

describe('选项与答案', () => {
  it('新增选项用没用过的标识，删除选项同时去掉答案', () => {
    const x = q({ answer: ['A', 'B'], kind: 'multi' });
    addOption(x);
    expect(x.options[2].value).toBe('C');
    removeOption(x, 0);
    expect(x.answer).toEqual(['B']);
    addOption(x);
    expect(x.options.map((o) => o.value)).toEqual(['B', 'C', 'A']);
  });
  it('至少保留两个选项，判断题不能增删', () => {
    const x = q();
    removeOption(x, 0);
    expect(x.options).toHaveLength(2);
    const j = newQuestion('judge', []);
    addOption(j);
    removeOption(j, 0);
    expect(j.options).toHaveLength(2);
  });
  it('单选只留一个答案，多选按选项顺序累加', () => {
    const s = q();
    toggleAnswer(s, 'B', true);
    expect(s.answer).toEqual(['B']);
    const m = q({ kind: 'multi', answer: ['B'] });
    toggleAnswer(m, 'A', true);
    expect(m.answer).toEqual(['A', 'B']);
    toggleAnswer(m, 'B', false);
    expect(m.answer).toEqual(['A']);
  });
  it('多选改单选时只保留第一个答案', () => {
    const m = q({ kind: 'single', answer: ['A', 'B'] });
    keepSingleAnswer(m);
    expect(m.answer).toEqual(['A']);
  });
  it('选项序号按位置显示', () => {
    expect([0, 1, 2].map(optionLetter)).toEqual(['A', 'B', 'C']);
  });
});

describe('题目列表操作', () => {
  it('上移下移越界不动', () => {
    const list = [q({ key: 'a' }), q({ key: 'b' })];
    moveQuestion(list, 0, -1);
    expect(list.map((x) => x.key)).toEqual(['a', 'b']);
    moveQuestion(list, 0, 1);
    expect(list.map((x) => x.key)).toEqual(['b', 'a']);
  });
  it('复制放在原题后面，是独立的新题', () => {
    const list = [q({ key: 'q1' }), q({ key: 'q2' })];
    duplicateQuestion(list, 0);
    expect(list.map((x) => x.key)).toEqual(['q1', 'q3', 'q2']);
    list[1].options[0].label = '改了';
    expect(list[0].options[0].label).toBe('甲');
  });
  it('导入追加到末尾，标识冲突时换新标识', () => {
    const list = [q({ key: 'q1' })];
    expect(appendImported(list, [q({ key: 'q1', title: '新' })])).toBe(true);
    expect(list.map((x) => x.key)).toEqual(['q1', 'q2']);
    expect(list[1].title).toBe('新');
  });
  it('导入后超出上限不追加', () => {
    const list = Array.from({ length: MAX_QUESTIONS }, (_, i) => q({ key: 'k' + i }));
    expect(appendImported(list, [q({ key: 'x' })])).toBe(false);
    expect(list).toHaveLength(MAX_QUESTIONS);
  });
});

describe('checkQuestions', () => {
  it('合格的题没有问题', () => {
    expect(checkQuestions([q()])).toEqual([]);
  });
  it('空卷', () => {
    expect(checkQuestions([])).toEqual(['试卷至少要有一道题']);
  });
  it('逐题给出全部问题', () => {
    const list = [
      q({ title: ' ', score: 0, answer: [] }),
      q({ options: [{ value: 'A', label: '同' }, { value: 'B', label: '同' }] }),
      q({ options: [{ value: 'A', label: '' }, { value: 'B', label: '乙' }] }),
      q({ answer: ['Z'] }),
      q({ answer: ['A', 'B'] })
    ];
    const text = checkQuestions(list).join('\n');
    expect(text).toContain('第 1 题：题干不能为空');
    expect(text).toContain('第 1 题：分值必须是 1 到 100 的整数');
    expect(text).toContain('第 1 题：没有设置正确答案');
    expect(text).toContain('第 2 题：选项“同”重复');
    expect(text).toContain('第 3 题：选项内容不能为空');
    expect(text).toContain('第 4 题：正确答案不在选项里');
    expect(text).toContain('第 5 题：只能有一个正确答案');
  });
  it('多选可以有多个答案', () => {
    expect(checkQuestions([q({ kind: 'multi', answer: ['A', 'B'] })])).toEqual([]);
  });
});

describe('答错率与统计', () => {
  const rows = [
    { no: 1, key: 'a', kind: 'single', title: 'x', wrongCount: 1 },
    { no: 2, key: 'b', kind: 'single', title: 'y', wrongCount: 3 },
    { no: 3, key: 'c', kind: 'judge', title: 'z', wrongCount: 0 }
  ];
  it('没有交卷时没有答错率', () => {
    expect(wrongRate(0, 0)).toBeUndefined();
    expect(formatRate(undefined)).toBe('-');
  });
  it('答错率 = 答错次数 / 交卷次数', () => {
    expect(wrongRate(1, 4)).toBe(0.25);
    expect(formatRate(0.25)).toBe('25.0%');
  });
  it('可按答错率排序，不排序保持题目顺序', () => {
    expect(buildWrongRows(rows, 4).map((r) => r.no)).toEqual([1, 2, 3]);
    expect(buildWrongRows(rows, 4, 'desc').map((r) => r.no)).toEqual([2, 1, 3]);
    expect(buildWrongRows(rows, 4, 'asc').map((r) => r.no)).toEqual([3, 1, 2]);
  });
  it('没有交卷时排序也不报错', () => {
    expect(buildWrongRows(rows, 0, 'desc').map((r) => r.no)).toEqual([1, 2, 3]);
  });
});

describe('其他', () => {
  it('重置次数只对未通过且已交卷的记录开放', () => {
    expect(canResetAttempt({ passed: false, status: 'submitted' })).toBe(true);
    expect(canResetAttempt({ passed: true, status: 'submitted' })).toBe(false);
    expect(canResetAttempt({ passed: false, status: 'doing' })).toBe(false);
  });
  it('多行原因拆成逐行并去掉空行', () => {
    expect(splitLines('a\r\n\n b \nc')).toEqual(['a', 'b', 'c']);
  });
  it('试卷状态文案', () => {
    expect(paperStateLabel({ latestVersionNo: 0, changed: true })).toBe('未发布');
    expect(paperStateLabel({ latestVersionNo: 2, changed: true })).toBe('有未发布修改');
    expect(paperStateLabel({ latestVersionNo: 2, changed: false })).toBe('已发布');
  });
});
