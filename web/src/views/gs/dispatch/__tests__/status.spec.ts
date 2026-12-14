import { describe, expect, it } from 'vitest';
import { admissionMeta, canInvite, canRevokeInvitation, canSelectInvitation } from '../status';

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
