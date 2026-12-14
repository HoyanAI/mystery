import { StatusMeta, statusMeta, toOptions } from '../visitor/status';

/** 问卷状态：0 启用、1 停用 */
export const QUESTIONNAIRE_STATUS: Record<string, StatusMeta> = {
  '0': { label: '启用', type: 'success' },
  '1': { label: '停用', type: 'warning' }
};

/** 版本状态：0 可用、1 停用 */
export const VERSION_STATUS: Record<string, StatusMeta> = {
  '0': { label: '可用', type: 'success' },
  '1': { label: '停用', type: 'warning' }
};

/** 计分模式 */
export const SCORE_MODES = [
  { value: 'pass_rate', label: '得分率（得分之和 ÷ 满分之和）' },
  { value: 'weighted', label: '加权（按题目权重）' }
];

export const scoreModeLabel = (v?: string): string => SCORE_MODES.find((m) => m.value === v)?.label.split('（')[0] ?? (v || '-');

export const questionnaireStatusOptions = toOptions(QUESTIONNAIRE_STATUS);
export { statusMeta };
