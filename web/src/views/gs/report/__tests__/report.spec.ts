import { describe, it, expect } from 'vitest';
import { fileKind, fileStatusMeta, moduleBarPercent, needsAuthFetch, passMeta, ratePercent, rateText, scoreText, sizeText, validateUpload } from '../report';

describe('rateText / ratePercent', () => {
  it('百分数显示', () => {
    expect(rateText(66.67)).toBe('66.67%');
    expect(rateText(100)).toBe('100%');
    expect(rateText('50.5')).toBe('50.5%');
  });
  it('空值', () => {
    expect(rateText(null)).toBe('—');
    expect(rateText(undefined)).toBe('—');
    expect(rateText('abc')).toBe('—');
  });
  it('进度限制在 0-100', () => {
    expect(ratePercent(120)).toBe(100);
    expect(ratePercent(-5)).toBe(0);
    expect(ratePercent(null)).toBe(0);
    expect(ratePercent(66.67)).toBe(66.67);
  });
});

describe('passMeta / scoreText', () => {
  it('合格标签', () => {
    expect(passMeta(true).label).toBe('合格');
    expect(passMeta(false).type).toBe('danger');
    expect(passMeta(null).label).toBe('—');
  });
  it('分数', () => {
    expect(scoreText(null)).toBe('—');
    expect(scoreText(0)).toBe('0');
    expect(scoreText('88.5')).toBe('88.5');
  });
  it('模块条比例', () => {
    expect(moduleBarPercent(50)).toBe(50);
    expect(moduleBarPercent(5, 10)).toBe(50);
    expect(moduleBarPercent(null)).toBe(0);
  });
});

describe('fileKind / needsAuthFetch', () => {
  it('类型判断', () => {
    expect(fileKind('application/pdf')).toBe('pdf');
    expect(fileKind('', 'a.PDF')).toBe('pdf');
    expect(fileKind('image/png')).toBe('image');
    expect(fileKind('audio/mpeg')).toBe('audio');
    expect(fileKind('video/mp4')).toBe('video');
    expect(fileKind('application/vnd.ms-excel', 'a.xlsx')).toBe('other');
  });
  it('本地地址需要令牌', () => {
    expect(needsAuthFetch('/gs/report/attachments/1/content')).toBe(true);
    expect(needsAuthFetch('//cdn.x/a')).toBe(false);
    expect(needsAuthFetch('https://s3.x/a')).toBe(false);
  });
});

describe('validateUpload', () => {
  const ok = { name: 'r.pdf', size: 1024 };
  it('通过', () => expect(validateUpload(ok, '报告')).toBe(''));
  it('标题必填', () => expect(validateUpload(ok, ' ')).toContain('标题'));
  it('未选文件', () => expect(validateUpload(null, 't')).toContain('选择'));
  it('类型限制', () => {
    expect(validateUpload({ name: 'a.exe', size: 1 }, 't')).toContain('只支持');
    expect(validateUpload({ name: 'noext', size: 1 }, 't')).toContain('只支持');
    expect(validateUpload({ name: 'a.JPG', size: 1 }, 't')).toBe('');
  });
  it('大小限制', () => {
    expect(validateUpload({ name: 'a.pdf', size: 50 * 1024 * 1024 }, 't')).toBe('');
    expect(validateUpload({ name: 'a.pdf', size: 50 * 1024 * 1024 + 1 }, 't')).toContain('50MB');
    expect(validateUpload({ name: 'a.pdf', size: 0 }, 't')).toContain('为空');
  });
});

describe('fileStatusMeta / sizeText', () => {
  it('状态', () => {
    expect(fileStatusMeta('published').label).toBe('已发布');
    expect(fileStatusMeta('withdrawn').label).toBe('已撤下');
    expect(fileStatusMeta('draft').label).toBe('草稿');
  });
  it('大小', () => {
    expect(sizeText(500)).toBe('500 B');
    expect(sizeText(2048)).toBe('2.0 KB');
    expect(sizeText(5 * 1024 * 1024)).toBe('5.0 MB');
    expect(sizeText(null)).toBe('—');
  });
});

import { groupQuestions } from '../report';
describe('groupQuestions', () => {
  it('按模块分组，未知模块归其他', () => {
    const g = groupQuestions([{ moduleKey: 'a', title: 'A', skipped: false }], [{ moduleKey: 'a' }, { moduleKey: 'x' }]);
    expect(g).toHaveLength(2);
    expect(g[0].questions).toHaveLength(1);
    expect(g[1].module.title).toBe('其他');
  });
});

import { questionScoreText, roundLabel } from '../report';
describe('roundLabel / questionScoreText', () => {
  it('轮次显示', () => {
    expect(roundLabel({ roundName: 'R1', startDate: '2026-01-01', endDate: '2026-01-31', releasedCount: 3 })).toBe('R1（2026-01-01 ~ 2026-01-31） · 已放行 3');
    expect(roundLabel({ roundName: 'R1' })).toBe('R1 · 已放行 0');
  });
  it('题目得分', () => {
    expect(questionScoreText(5, 10)).toBe('5 / 10');
    expect(questionScoreText(null, 10)).toBe('— / 10');
    expect(questionScoreText(5, null)).toBe('5');
  });
});
