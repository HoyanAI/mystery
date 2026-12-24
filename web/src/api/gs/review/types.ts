export type ReviewStatus = 'scoring' | 'rescoring' | 'qc';
export type ScoreSource = 'visitor' | 'ai' | 'ck';
export type AiStatus = 'ok' | 'failed' | 'pending';

export interface ReviewReturn {
  fromStepName: string;
  toStepName: string;
  reason: string;
  returnedAt: string;
  operatorName?: string;
  /** CK 退回访问员后，访问员已重新提交。 */
  visitorCorrection?: boolean;
}

export interface ReviewTaskVO {
  taskId: number | string;
  roundId: number | string;
  roundName: string;
  storeCode: string;
  storeName: string;
  city: string;
  visitorId?: number | string;
  visitorName?: string;
  status: ReviewStatus | string;
  currentStep: string;
  currentStepName: string;
  submitCount: number;
  /** 服务端按当前审核步骤和账号权限判断是否只读。 */
  ckReadOnly?: boolean;
  pendingReturn?: ReviewReturn;
  pendingCount: number;
  aiFailedCount: number;
  total?: string | number | null;
  qcSampled: boolean;
  lastSubmitTime?: string;
}

export interface ReviewQuery extends PageQuery {
  roundId?: number | string;
  status?: string;
  step?: string;
  qcSampled?: boolean;
  storeCode?: string;
  aiFailed?: boolean;
  pendingReturn?: boolean;
}

export interface ReviewTaskInfo extends ReviewTaskVO {
  finalPrice?: string | number;
  returnReason?: string;
}

export interface StepOption {
  key: string;
  name: string;
}

export interface ModuleScore {
  moduleKey: string;
  title: string;
  score?: string | number | null;
  skipped: boolean;
}

export interface QuestionOption {
  label: string;
  value: string | number;
  score?: string | number;
}

export interface ReviewAttachment {
  attachmentId: number | string;
  fileName: string;
  contentType: string;
  fileSize: number;
  previewUrl: string | null;
  /** 超过保存期限已清理 */
  cleared?: boolean;
}

export interface ReviewSubmissionAnswer {
  questionKey: string;
  title: string;
  value: unknown;
  kind?: string;
  options?: QuestionOption[] | null;
  maxRating?: number | null;
}

export interface ReviewSubmissionAttachment extends ReviewAttachment {
  questionKey: string;
}

export interface ReviewSubmission {
  sheetId: number | string;
  visitorId: number | string;
  visitorName?: string | null;
  versionId: number | string;
  submitNo: number;
  submittedAt?: string | null;
  returnedAt?: string | null;
  returnReason?: string | null;
  available: boolean;
  answers: ReviewSubmissionAnswer[];
  attachments: ReviewSubmissionAttachment[];
}

export interface ReviewDictation {
  dictationId: number | string;
  status?: 'transcribing' | 'done' | 'failed' | string;
  transcript?: string | null;
  organized?: string | null;
  durationSec?: number | null;
  createTime?: string;
  audioUrl?: string | null;
}

export interface CkLayer {
  judged?: string | number | null;
  value?: unknown;
  comment?: string | null;
  operatorName?: string;
  time?: string;
}

export interface ReviewQuestion {
  questionKey: string;
  moduleKey: string;
  title: string;
  kind: string;
  scoreSource: ScoreSource;
  hiddenFromVisitor: boolean;
  /** 按本次访问员提交内容计算，可能与 CK 改答后的计分路径不同 */
  visitorVisible?: boolean;
  score: string | number;
  options?: QuestionOption[] | null;
  maxRating?: number | null;
  visitor?: { value?: unknown } | null;
  ai?: { status: AiStatus; judged?: string | number | null; comment?: string | null } | null;
  ck?: CkLayer | null;
  final?: { value?: unknown; judged?: string | number | null; layer?: string } | null;
  earned?: string | number | null;
  skipped: boolean;
  needsJudge: boolean;
  changedByVisitor: boolean;
  attachments?: ReviewAttachment[] | null;
  dictations?: ReviewDictation[] | null;
}

export interface ReviewDetail {
  task: ReviewTaskInfo;
  returnHistory?: ReviewReturn[];
  steps: StepOption[];
  currentStep: string | null;
  isQcStep: boolean;
  returnTargets: StepOption[];
  modules: ModuleScore[];
  questions: ReviewQuestion[];
  total?: string | number | null;
  missing: string[];
}

export interface JudgementItem {
  questionKey: string;
  judged: number | null;
  value: unknown;
  comment: string;
}

export interface ReviewActionResult {
  status: string;
  currentStep?: string;
}

export interface BatchReleaseResult {
  released: number;
  skippedSampled: number;
  failed: number;
  remaining: number;
}

export interface ReportVersionVO {
  reportId: number | string;
  versionNo: number;
  source: string;
  total: string | number;
  moduleScores: unknown;
  createTime: string;
}
