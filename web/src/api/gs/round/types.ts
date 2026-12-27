/** 轮次状态：draft 草稿、running 执行中、closing 收尾中、finished 已完结 */
export type RoundStatus = 'draft' | 'running' | 'closing' | 'finished';

export interface RoundVO extends BaseEntity {
  roundId: number | string;
  projectId: number | string;
  projectName: string;
  roundName: string;
  questionnaireId: number | string;
  versionId: number | string;
  questionnaireName: string;
  versionNo: number;
  versionName?: string;
  /** yyyy-MM-dd */
  startDate: string;
  endDate: string;
  admissionRequired: boolean;
  /** 本轮锁定的考试试卷版本，空表示没有配置考试 */
  examVersionId?: number | string | null;
  examPaperId?: number | string;
  examPaperName?: string;
  examVersionNo?: number;
  status: RoundStatus | string;
  storeCount: number;
  taskCount: number;
  publishedTime?: string;
}

export interface RoundForm {
  roundId?: number | string;
  projectId?: number | string;
  roundName: string;
  versionId?: number | string;
  startDate: string;
  endDate: string;
  admissionRequired: boolean;
  examVersionId?: number | string | null;
}

export interface RoundQuery extends PageQuery {
  projectId?: number | string;
  roundName: string;
  status: string;
}

export interface RoundStoreVO {
  id: number | string;
  storeId: number | string;
  storeCode: string;
  storeName: string;
  city: string;
  region: string;
  /** 字符串数值 */
  basePrice: string;
}

export interface RoundStoreItem {
  storeId: number | string;
  basePrice: string | number;
}

export interface RoundStoreAddForm {
  items: RoundStoreItem[];
  expectedRoundStatus?: string;
}

export type RoundImportMode = 'replace' | 'append';

/** 导入逐行结果（后端按此对齐：有错误时整批不写入） */
export interface RoundImportRow {
  rowNum: number;
  storeCode: string;
  message: string;
}

/** 失败时 code 非 200，data 为 successCount 0、failCount 与逐行错误；成功时 rows 为空 */
export interface RoundImportResult {
  successCount: number;
  failCount: number;
  rows: RoundImportRow[];
}
export type RoundOptionVO = Pick<RoundVO, 'roundId' | 'roundName'>;
export type RoundProjectOptionVO = Pick<RoundVO, 'projectId' | 'projectName'>;

export interface OptionQuery extends Partial<PageQuery> {
  keyword?: string;
}

export interface OptionPage<T> {
  rows: T[];
  total: number;
}

/** 轮次可选的试卷版本 */
export interface RoundExamOptionVO {
  versionId: number | string;
  paperId: number | string;
  paperName: string;
  versionNo: number;
}
