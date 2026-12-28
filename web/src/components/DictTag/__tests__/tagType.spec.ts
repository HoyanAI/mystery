import { describe, expect, it } from 'vitest';
import { dictTagType } from '../tagType';

describe('内置字典标签', () => {
  it.each([
    ['sys_normal_disable', '0', 'primary', 'success'],
    ['sys_normal_disable', '1', 'danger', 'info'],
    ['sys_notice_status', '0', 'primary', 'success'],
    ['sys_notice_status', '1', 'danger', 'info'],
    ['sys_common_status', '0', 'primary', 'success'],
    ['sys_common_status', '1', 'danger', 'danger'],
    ['sys_oper_type', '3', 'danger', 'info'],
    ['sys_oper_type', '5', 'warning', 'info'],
    ['sys_notice_type', '2', 'success', 'info'],
    ['sys_yes_no', 'N', 'danger', 'info']
  ] as const)('%s 的 %s 按用途显示', (type, dictValue, listClass, expected) => {
    expect(dictTagType(type, { dictValue, listClass, cssClass: '' })).toBe(expected);
  });

  it('保留自定义字典、扩展值、用户指定的样式与 CSS 类', () => {
    const item = { dictValue: '0', listClass: 'primary', cssClass: '' } as const;
    expect(dictTagType('custom_type', item)).toBe('primary');
    expect(dictTagType('sys_normal_disable', { ...item, dictValue: '2' })).toBe('primary');
    expect(dictTagType('sys_normal_disable', { ...item, listClass: 'warning' })).toBe('warning');
    expect(dictTagType('sys_normal_disable', { ...item, cssClass: 'custom' })).toBe('primary');
  });
});
