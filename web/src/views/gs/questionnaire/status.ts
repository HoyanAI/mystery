import type { QuestionnaireVO } from '@/api/gs/questionnaire/types';
import { StatusMeta, statusMeta, toOptions } from '../visitor/status';

const QUESTIONNAIRE_STATUS = {
  draft: { label: '草稿', type: 'info' },
  published: { label: '已发布', type: 'success' },
  disabled: { label: '停用', type: 'warning' }
} satisfies Record<string, StatusMeta>;

/** 停用的历史草稿仍要保留启用入口。保存新草稿不会替换已发布版本。 */
export function questionnaireStatus(row: QuestionnaireVO) {
  if (row.status === '1') return QUESTIONNAIRE_STATUS.disabled;
  return row.latestVersionNo > 0 ? QUESTIONNAIRE_STATUS.published : QUESTIONNAIRE_STATUS.draft;
}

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
