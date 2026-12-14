export type AppealStatus = 'submitted' | 'ops_checking' | 'pending_am' | 'rejected' | 'adjusted' | 'closed';

export interface AppealQuery extends PageQuery {
  status?: string;
  roundId?: number | string;
  storeCode?: string;
}

export interface AppealRow {
  appealId: number | string;
  taskId: number | string;
  roundId: number | string;
  roundName?: string;
  storeId?: number | string;
  storeCode: string;
  storeName: string;
  status: AppealStatus | string;
  content?: string;
  submitter?: number | string;
  submitterName?: string;
  submitTime?: string;
  reportVersionNo?: number;
  newVersionNo?: number | null;
}

/** 申诉对象（提交后返回） */
export type AppealVo = AppealRow;

export interface AppealLog {
  action: string;
  fromStatus?: string | null;
  toStatus?: string | null;
  reason?: string | null;
  operatorName?: string;
  operTime?: string;
}

export interface AppealOption {
  label: string;
  value: string | number;
  score?: string | number;
}

/** 可调整的题目 */
export interface AppealQuestion {
  questionKey: string;
  moduleKey: string;
  moduleTitle?: string;
  title: string;
  kind: string;
  scoreSource?: string;
  maxScore?: number | string | null;
  options?: AppealOption[] | null;
  maxRating?: number | null;
  /** 当前最终答案 */
  answer?: unknown;
  /** 当前判定分 */
  judged?: number | string | null;
  earned?: number | string | null;
  layer?: string | null;
  skipped?: boolean;
  needsJudge?: boolean;
  judgeEditable?: boolean;
  valueEditable?: boolean;
  appealAdjusted?: boolean;
  appealJudged?: number | string | null;
  appealValue?: unknown;
  appealComment?: string | null;
}

export type AppealActionName = 'accept' | 'check' | 'reject' | 'adjust' | 'withdraw' | 'confirm' | 'close';

export interface AppealDetail extends AppealRow {
  actions?: AppealActionName[];
  opsNote?: string | null;
  opsByName?: string | null;
  opsTime?: string | null;
  decisionNote?: string | null;
  decidedByName?: string | null;
  decidedTime?: string | null;
  closeReason?: string | null;
  closedByName?: string | null;
  closedTime?: string | null;
  logs: AppealLog[];
  adjustable?: AppealQuestion[];
}

export interface AppealItem {
  questionKey: string;
  judged: number | null;
  value: unknown;
  comment: string;
}

export interface AppealAdjustBody {
  note: string;
  items: AppealItem[];
}

export interface AppealPreview {
  currentTotal?: number | string | null;
  total?: number | string | null;
  passLine?: number | string | null;
  currentPassed?: boolean | null;
  passed?: boolean | null;
  modules: Array<{ moduleKey: string; title: string; currentScore?: number | string | null; score?: number | string | null }>;
  questions: Array<{
    questionKey: string;
    title?: string;
    maxScore?: number | string | null;
    currentEarned?: number | string | null;
    earned?: number | string | null;
    answer?: unknown;
    judged?: number | string | null;
    skipped?: boolean;
    changed?: boolean;
  }>;
}
