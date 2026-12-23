/** 计分模式：pass_rate 得分率、weighted 加权 */
export type ScoreMode = 'pass_rate' | 'weighted';

export interface QuestionnaireVO extends BaseEntity {
  questionnaireId: number | string;
  projectId: number | string;
  questionnaireName: string;
  scoreMode: ScoreMode | string;
  latestVersionNo: number;
  /** 0 启用、1 停用 */
  status: string;
}

export interface QuestionnaireForm {
  questionnaireId?: number | string;
  projectId?: number | string;
  questionnaireName: string;
  scoreMode: ScoreMode | string;
}

export interface QuestionnaireQuery extends PageQuery {
  projectId?: number | string;
  questionnaireName: string;
  /** 列表按发布状态筛选，轮次等入口仍可按整卷开关 0/1 查询 */
  status: '' | 'draft' | 'published' | 'disabled' | '0' | '1';
}

export interface QuestionnaireDetail {
  questionnaireId: number | string;
  projectId: number | string;
  questionnaireName: string;
  scoreMode: ScoreMode | string;
  latestVersionNo: number;
  status: string;
  /** 草稿结构（契约数组），没有时为空 */
  schema: unknown;
  trialPassed: boolean;
}

export interface QuestionnaireCloneForm {
  projectId: number | string;
  questionnaireName: string;
}

export interface VersionVO {
  versionId: number | string;
  questionnaireId: number | string;
  versionNo: number;
  versionName?: string | null;
  scoreMode: string;
  /** 0 可用、1 停用 */
  status: string;
  publishedTime: string;
}

export interface VersionQuestionRow {
  questionKey: string;
  moduleKey: string;
  kind: string;
  title: string;
  sort: number;
  score: number;
  weight: number;
  required: boolean;
  scoreSource: string;
  hiddenFromVisitor: boolean;
  hiddenFromClient: boolean;
  transcribe: boolean;
  options: Array<{ label: string; value: string; score?: number }> | null;
  jumps: Record<string, string> | null;
  extra: Record<string, unknown> | null;
}

export interface VersionDetail {
  versionId: number | string;
  questionnaireId: number | string;
  versionNo: number;
  versionName?: string | null;
  scoreMode: string;
  status: string;
  renderSchema: unknown;
  modules: Array<{ moduleKey: string; title: string; sort: number }>;
  questions: VersionQuestionRow[];
}

export interface TrialResult {
  skipped: string[];
  skippedModules: string[];
  questionScores: Record<string, number>;
  moduleScores: Record<string, number | null>;
  total: number | null;
  missingRequired: string[];
  passed: boolean;
}

export interface PublishRound {
  roundId: number | string;
  roundName: string;
  status: 'running' | 'closing';
  versionNo: number;
  /** 同一人多店只计一次，已开始人数包含已提交人数。 */
  startedCount: number;
  submittedCount: number;
}

export interface PublishImpact {
  rounds: PublishRound[];
}

export interface PublishResult extends PublishImpact {
  versionId: number | string;
  versionNo: number;
  versionName?: string | null;
}
