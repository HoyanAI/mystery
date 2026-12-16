import { describe, expect, it } from 'vitest';
import { MAIL_BIZ_TYPE, bizTypeLabel } from '../status';

describe('邮件业务类型', () => {
  it('提供申诉筛选值并在记录中显示同名标签', () => {
    expect(MAIL_BIZ_TYPE.appeal).toBe('申诉');
    expect(bizTypeLabel('appeal')).toBe('申诉');
    expect(Object.keys(MAIL_BIZ_TYPE)).toEqual(['invitation', 'task', 'reminder', 'appeal']);
  });
});
