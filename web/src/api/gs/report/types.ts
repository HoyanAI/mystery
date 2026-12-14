export interface ReportRound {
  roundId: number | string;
  roundName: string;
  startDate?: string;
  endDate?: string;
  releasedCount: number;
}

export interface ReportTaskQuery extends PageQuery {
  roundId?: number | string;
  region?: string;
  subRegion?: string;
  city?: string;
  storeCode?: string;
}

export interface ReportTaskRow {
  taskId: number | string;
  roundId: number | string;
  roundName?: string;
  storeId?: number | string;
  storeCode: string;
  storeName: string;
  province?: string;
  city?: string;
  region?: string;
  subRegion?: string;
  total?: number | string | null;
  passLine?: number | string | null;
  passed?: boolean | null;
  versionNo?: number;
  releasedTime?: string;
  publishedFileCount?: number;
}

export interface ReportAttachment {
  attachmentId: number | string;
  fileName: string;
  contentType?: string;
  fileSize?: number | null;
  audio?: boolean;
  /** 客户无权限时为 false */
  allowed?: boolean;
  /** 超过保存期限已清理 */
  cleared?: boolean;
}

export interface ReportQuestion {
  questionKey: string;
  title: string;
  kind: string;
  answerText?: string | null;
  /** 得分，跳过为 null */
  score?: number | string | null;
  /** 分值 */
  maxScore?: number | string | null;
  skipped: boolean;
  hiddenFromClient?: boolean;
  attachments?: ReportAttachment[];
}

export interface ReportModule {
  moduleKey: string;
  title: string;
  score?: number | string | null;
  skipped: boolean;
  questions: ReportQuestion[];
}

export interface ReportVersion {
  versionNo: number;
  source?: string;
  total?: number | string | null;
  createTime?: string;
}

export interface ReportPublishedFile {
  fileId: number | string;
  title: string;
  versionNo: number;
  fileName?: string;
  contentType?: string;
  fileSize?: number;
  publishedTime?: string;
  previewable?: boolean;
}

export interface ReportDetail {
  taskId: number | string;
  roundName: string;
  storeCode: string;
  storeName: string;
  province?: string;
  city?: string;
  region?: string;
  subRegion?: string;
  address?: string;
  versionNo: number;
  total?: number | string | null;
  passLine?: number | string | null;
  passed?: boolean | null;
  releasedTime?: string;
  audioAllowed?: boolean;
  attachmentAllowed?: boolean;
  modules: ReportModule[];
  versions: ReportVersion[];
  files: ReportPublishedFile[];
  appeal?: ReportAppealInfo | null;
}

export interface ReportAppealInfo {
  canAppeal: boolean;
  reason?: string | null;
  openAppealId?: number | string | null;
  openStatus?: string | null;
  windowEnd?: string | null;
}

export type SummaryDimension = 'national' | 'region' | 'subRegion' | 'store';

export interface SummaryRow {
  key: string;
  label: string;
  region?: string;
  storeCode?: string;
  taskCount: number;
  releasedCount: number;
  completionRate?: number | null;
  avgTotal?: number | null;
  passCount: number;
  passRate?: number | null;
}

export interface ModuleAverage {
  moduleKey: string;
  title: string;
  avg?: number | null;
}

export interface ReportSummary {
  passLine?: number | string | null;
  rows: SummaryRow[];
  moduleAverages?: ModuleAverage[];
}

export type ReportFileStatus = 'draft' | 'published' | 'withdrawn';

export interface ReportFileVersion {
  versionNo: number;
  fileName: string;
  contentType?: string;
  fileSize?: number;
  createBy?: string;
  createTime?: string;
}

export interface ReportFileVO {
  fileId: number | string;
  taskId?: number | string;
  createTime?: string;
  title: string;
  status: ReportFileStatus;
  currentVersion: number;
  publishedTime?: string;
  versions: ReportFileVersion[];
}

export interface ReportUrl {
  url: string;
  fileName?: string;
  contentType?: string;
  inline?: boolean;
  versionNo?: number;
}
