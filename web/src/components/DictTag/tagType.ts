import type { DictDataVO } from '@/api/system/dict/data/types';

// 只转换系统内置字典的旧默认样式，保留自定义类型、键值和 CSS 类。
const builtInTagTypes: Record<string, ElTagType> = {
  'sys_normal_disable:0:primary': 'success',
  'sys_normal_disable:1:danger': 'info',
  'sys_notice_status:0:primary': 'success',
  'sys_notice_status:1:danger': 'info',
  'sys_show_hide:0:primary': 'success',
  'sys_show_hide:1:danger': 'info',
  'sys_common_status:0:primary': 'success',
  'sys_yes_no:Y:primary': 'info',
  'sys_yes_no:N:danger': 'info',
  'sys_notice_type:1:warning': 'info',
  'sys_notice_type:2:success': 'info',
  // 日志的操作类型只做分类，执行结果由单独的状态列显示。
  'sys_oper_type:3:danger': 'info',
  'sys_oper_type:4:primary': 'info',
  'sys_oper_type:5:warning': 'info',
  'sys_oper_type:6:warning': 'info',
  'sys_oper_type:7:danger': 'info',
  'sys_oper_type:8:warning': 'info',
  'sys_oper_type:9:danger': 'info'
};

export function dictTagType(
  dictType: string,
  { dictValue, listClass, cssClass }: Pick<DictDataVO, 'dictValue' | 'listClass' | 'cssClass'>
): ElTagType {
  if (cssClass) return listClass;
  return builtInTagTypes[`${dictType}:${dictValue}:${listClass}`] ?? listClass;
}
