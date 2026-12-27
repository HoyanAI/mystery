import type { ExamScope } from '@/api/gs/exam/types';

/** 两种考试用不同前缀的权限码 */
export const examPerm = (scope: ExamScope, action: 'list' | 'edit' | 'publish' | 'reset'): string =>
  (scope === 'project' ? 'gs:exam:' : 'gs:examGlobal:') + action;
