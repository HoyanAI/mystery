/** 考试范围：project 项目考试，global 通识考试 */
export type ExamScope = 'project' | 'global';

export type QuestionKind = 'single' | 'multi' | 'judge';

export interface ExamOption {
  /** 选项标识，字母数字下划线 1-32 位，卷内同题唯一 */
  value: string;
  label: string;
}

export interface ExamQuestion {
  /** 题目标识，卷内唯一 */
  key: string;
  kind: QuestionKind;
  title: string;
  options: ExamOption[];
  /** 正确选项的 value */
  answer: string[];
  /** 分值 1-100 */
  score: number;
  analysis: string;
}

export interface ExamMaterialVO {
  materialId: number | string;
  title: string;
  kind: 'pdf' | 'video' | string;
  fileName: string;
  fileSize: number;
  partSize: number;
  partCount: number;
  status: string;
}

export interface ExamPaperVO {
  paperId: number | string;
  scope: ExamScope;
  projectId?: number | string;
  paperName: string;
  passRate: number;
  /** 0 不限 */
  maxAttempts: number;
  shuffle: boolean;
  reusePassed: boolean;
  /** 0 表示从未发布 */
  latestVersionNo: number;
  /** 草稿有未发布的修改 */
  changed: boolean;
  /** 0 启用，1 停用 */
  status: string;
  updateTime?: string;
  /** 只有详情带 */
  questions?: ExamQuestion[];
  materials?: ExamMaterialVO[];
}

export interface ExamDraftForm {
  paperName: string;
  questions: ExamQuestion[];
  materialIds: Array<number | string>;
  passRate: number;
  maxAttempts: number;
  shuffle: boolean;
  reusePassed: boolean;
}

export interface ExamPaperCreateForm {
  projectId: number | string;
  paperName: string;
}

export interface ExamVersionVO {
  versionId: number | string;
  versionNo: number;
  questionCount: number;
  materialCount: number;
  passRate: number;
  maxAttempts: number;
  shuffle: boolean;
  publishedTime?: string;
}

export interface ExamAttemptQuery extends PageQuery {
  roundId?: number | string;
  keyword?: string;
  passed?: boolean;
}

export interface ExamAttemptVO {
  attemptId: number | string;
  visitorId: number | string;
  visitorName: string;
  roundId?: number | string;
  roundName?: string;
  versionNo: number;
  attemptNo: number;
  /** doing 作答中，submitted 已交卷 */
  status: string;
  score?: number;
  totalScore?: number;
  passed?: boolean;
  /** 已被重置，不再计入次数 */
  voided?: boolean;
  /** 后端判断的重置业务资格 */
  canReset: boolean;
  startTime?: string;
  submitTime?: string;
}

export interface ExamStatsQuestion {
  no: number;
  key: string;
  kind: QuestionKind | string;
  title: string;
  wrongCount: number;
}

export interface ExamStatsVO {
  versionNo: number;
  visitorCount: number;
  passedCount: number;
  firstPassCount: number;
  submitCount: number;
  questions: ExamStatsQuestion[];
}

export interface ExamMaterialInitForm {
  title: string;
  fileName: string;
  contentType: string;
  fileSize: number;
}

export interface ExamPartUrl {
  partNumber: number;
  url: string;
}
