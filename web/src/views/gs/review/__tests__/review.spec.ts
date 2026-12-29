import { describe, it, expect } from 'vitest';
import type { ReviewQuestion } from '@/api/gs/review/types';
import { answerText, changedItems, firstEditError, dictationDone, dictationStatus, formatDuration, groupByModule, hasDictations, initEdit, mediaKind, needsAuthFetch, nextStepName, stepStates, validateJudged } from '../review';

const q = (over: Partial<ReviewQuestion>): ReviewQuestion => ({
  questionKey: 'q1',
  moduleKey: 'm1',
  title: '题',
  kind: 'text',
  scoreSource: 'ck',
  hiddenFromVisitor: false,
  score: 10,
  skipped: false,
  needsJudge: true,
  changedByVisitor: false,
  ...over
});

describe('answerText', () => {
  const opts = [
    { label: '是', value: 'y' },
    { label: '否', value: 'n' }
  ];
  it('选项显示文字', () => {
    expect(answerText({ kind: 'single', options: opts }, 'y')).toBe('是');
    expect(answerText({ kind: 'multi', options: opts }, ['y', 'n'])).toBe('是、否');
  });
  it('评分显示 x/max', () => expect(answerText({ kind: 'rating', maxRating: 5 }, 4)).toBe('4/5'));
  it('空值未作答', () => {
    expect(answerText({ kind: 'text' }, null)).toBe('未作答');
    expect(answerText({ kind: 'multi' }, [])).toBe('未作答');
  });
  it('评分 0 不算空', () => expect(answerText({ kind: 'rating', maxRating: 5 }, 0)).toBe('0/5'));
  it.each(['image', 'audio', 'video', 'document'])('附件题 %s 按已上传记录显示，兼容空列表和已清理附件', (kind) => {
    const attachment = { attachmentId: '1', fileName: 'evidence', contentType: 'application/octet-stream', fileSize: 10, previewUrl: null };
    expect(answerText({ kind, attachments: [attachment] }, null)).toBe('已上传（1 个附件）');
    expect(answerText({ kind, attachments: [attachment, { ...attachment, attachmentId: '2', cleared: true }] }, null)).toBe('已上传（2 个附件，1 个已清理）');
    expect(answerText({ kind, attachments: [{ ...attachment, cleared: true }] }, null)).toBe('已上传（1 个附件，1 个已清理）');
    expect(answerText({ kind, attachments: [] }, null)).toBe('未作答');
    expect(answerText({ kind }, null)).toBe('未作答');
    expect(answerText({ kind: 'text', attachments: [attachment] }, null)).toBe('未作答');
  });
});

describe('validateJudged', () => {
  it('范围与小数位', () => {
    expect(validateJudged(null, 10)).toBe('');
    expect(validateJudged(0, 10)).toBe('');
    expect(validateJudged(10, 10)).toBe('');
    expect(validateJudged(10.01, 10)).toContain('不能超过');
    expect(validateJudged(-1, 10)).toContain('小于');
    expect(validateJudged(1.234, 10)).toContain('2 位小数');
    expect(validateJudged(1.25, 10)).toBe('');
  });
});

describe('changedItems', () => {
  const qs = [
    q({ questionKey: 'a', ck: { judged: '3', comment: '' } }),
    q({ questionKey: 'b' }),
    q({ questionKey: 'c', scoreSource: 'visitor', kind: 'single', visitor: { value: 'y' } }),
    q({ questionKey: 'd', skipped: true })
  ];
  const edits = () => Object.fromEntries(qs.map((x) => [x.questionKey, initEdit(x)]));
  it('选答题不提交或校验判定分', () => {
    const optional = q({ score: 0, needsJudge: false, scoreSource: 'ai' });
    const data = { q1: { ...initEdit(optional), judged: 5 } };
    expect(changedItems([optional], data, false)).toEqual([]);
    expect(firstEditError([optional], data, false)).toBe('');
  });
  it('未改动为空', () => expect(changedItems(qs, edits(), false)).toEqual([]));
  it('只含改动过的题，跳过与 QC 不提交', () => {
    const e = edits();
    e.a.judged = 4;
    e.a.comment = ' 备注 ';
    e.b.comment = ' 备注 ';
    e.c.value = 'n';
    e.c.valueDirty = true;
    e.d.judged = 1;
    expect(changedItems(qs, e, false)).toEqual([
      { questionKey: 'a', judged: 4, value: null, comment: '备注' },
      { questionKey: 'b', judged: null, value: null, comment: '备注' },
      { questionKey: 'c', judged: null, value: 'n', comment: '' }
    ]);
    expect(changedItems(qs, e, true)).toEqual([]);
  });
  it('只改备注带上已有判定分，清空判定分不算改动并提示', () => {
    const e = edits();
    e.a.comment = '说明';
    expect(changedItems(qs, e, false)).toEqual([{ questionKey: 'a', judged: 3, value: null, comment: '说明' }]);
    const e2 = edits();
    e2.a.judged = null;
    expect(changedItems(qs, e2, false)).toEqual([]);
    expect(firstEditError(qs, e2, false)).toContain('不能清空');
  });
  it('校验错误定位到题', () => {
    const e = edits();
    e.a.judged = 11;
    expect(firstEditError(qs, e, false)).toContain('不能超过');
    expect(firstEditError(qs, e, true)).toBe('');
  });
});

describe('steps', () => {
  const steps = [
    { key: 'ck', name: 'CK 审核' },
    { key: 'qc', name: 'QC' }
  ];
  it('状态与下一步', () => {
    expect(stepStates(steps, 'qc').map((s) => s.state)).toEqual(['done', 'current']);
    expect(stepStates(steps, 'x').map((s) => s.state)).toEqual(['todo', 'todo']);
    expect(nextStepName(steps, 'ck')).toBe('QC');
    expect(nextStepName(steps, 'qc')).toBe('放行');
  });
});

describe('其他', () => {
  it('分组保持顺序，未知模块归其他', () => {
    const g = groupByModule([{ moduleKey: 'm1', title: 'M1', skipped: false }], [q({ questionKey: 'a' }), q({ questionKey: 'b', moduleKey: 'zz' })]);
    expect(g.map((x) => x.module.title)).toEqual(['M1', '其他']);
  });
  it('附件类型与取令牌判断', () => {
    expect(mediaKind('image/png')).toBe('image');
    expect(mediaKind('audio/mp3')).toBe('audio');
    expect(mediaKind(undefined)).toBe('file');
    expect(needsAuthFetch('/gs/review/attachments/1/content')).toBe(true);
    expect(needsAuthFetch('https://x/y')).toBe(false);
    expect(needsAuthFetch('//x/y')).toBe(false);
  });
});

describe('dictation helpers', () => {
  it('formatDuration', () => {
    expect(formatDuration(0)).toBe('00:00');
    expect(formatDuration(65)).toBe('01:05');
    expect(formatDuration(600)).toBe('10:00');
    expect(formatDuration(59.6)).toBe('01:00');
    expect(formatDuration(null)).toBe('—');
    expect(formatDuration(undefined)).toBe('—');
    expect(formatDuration(-1)).toBe('—');
    expect(formatDuration(NaN)).toBe('—');
  });
  it('hasDictations', () => {
    expect(hasDictations({})).toBe(false);
    expect(hasDictations({ dictations: null })).toBe(false);
    expect(hasDictations({ dictations: [] })).toBe(false);
    expect(hasDictations({ dictations: [{ dictationId: 1 }] })).toBe(true);
  });
});

describe('dictation status', () => {
  it('status label and done', () => {
    expect(dictationStatus('transcribing').label).toBe('转写中');
    expect(dictationStatus('failed').type).toBe('danger');
    expect(dictationStatus(undefined).label).toBe('已完成');
    expect(dictationDone('done')).toBe(true);
    expect(dictationDone(undefined)).toBe(true);
    expect(dictationDone('failed')).toBe(false);
    expect(dictationDone('transcribing')).toBe(false);
  });
});
