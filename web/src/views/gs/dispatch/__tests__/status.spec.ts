import { describe, expect, it } from 'vitest';
import { admissionMeta, admissionSourceLabel, canInvite, examMeta, canRevokeInvitation, canSelectInvitation } from '../status';

describe('canInvite', () => {
  it('触犯重复限制不可勾选', () => {
    expect(canInvite({ repeatBlocked: true })).toBe(false);
    expect(canInvite({ repeatBlocked: false })).toBe(true);
    expect(canInvite({})).toBe(true);
  });
});

describe('邀请状态可执行操作', () => {
  it('只有已接受可确认承接人', () => {
    expect(['sent', 'accepted', 'rejected', 'expired', 'revoked', 'selected', 'unselected'].filter(canSelectInvitation)).toEqual(['accepted']);
  });
  it('已发出与已接受可撤销', () => {
    expect(['sent', 'accepted', 'rejected', 'expired', 'revoked', 'selected', 'unselected'].filter(canRevokeInvitation)).toEqual(['sent', 'accepted']);
  });
});

describe('admissionMeta', () => {
  it('通过与未通过', () => {
    expect(admissionMeta(true).label).toBe('已通过');
    expect(admissionMeta(false).label).toBe('未通过');
  });
});

describe('examMeta', () => {
  it('没有考试显示空，由页面显示 —', () => {
    expect(examMeta(undefined)).toBeUndefined();
    expect(examMeta(null)).toBeUndefined();
    expect(examMeta('')).toBeUndefined();
  });
  it('六种状态', () => {
    expect(examMeta('reusable')?.label).toBe('可免考');
    expect(examMeta('todo')?.label).toBe('未考');
    expect(examMeta('doing')?.label).toBe('考试中');
    expect(examMeta('exhausted')?.label).toBe('次数已用完');
    expect(examMeta('passed')?.label).toBe('已通过');
  });
  it('未通过带已考次数', () => {
    expect(examMeta('failed', 2)?.label).toBe('未通过（已考 2 次）');
    expect(examMeta('failed', 0)?.label).toBe('未通过');
  });
});

describe('admissionSourceLabel', () => {
  it('标出考试通过或前台标记', () => {
    expect(admissionSourceLabel('exam')).toBe('考试通过');
    expect(admissionSourceLabel('manual')).toBe('前台标记');
    expect(admissionSourceLabel(undefined)).toBe('');
  });
});
