/** 任务状态 */
export type TaskStatus = 'unassigned' | 'gated' | 'ready' | 'doing' | 'scoring' | 'qc' | 'returned' | 'released' | 'cancelled';

export interface TaskVO {
  taskId: number | string;
  roundId: number | string;
  roundName: string;
  storeId: number | string;
  storeCode: string;
  storeName: string;
  province: string;
  city: string;
  region: string;
  subRegion: string;
  address: string;
  basePrice: string;
  finalPrice: string;
  visitorId?: number | string;
  visitorName?: string;
  status: TaskStatus | string;
  currentStep?: string;
  readyTime?: string;
  cancelReason?: string;
  createTime: string;
}

export interface PriceAdjustVO {
  adjustId: number | string;
  oldPrice: string;
  newPrice: string;
  /** 相对基准价上调百分比 */
  ratio: string | number;
  reason: string;
  /** approved、pending、rejected */
  status: string;
  applicantName: string;
  approverName?: string;
  approveTime?: string;
  approveRemark?: string;
  createTime: string;
}

export interface AuditLogVO {
  action: string;
  reason?: string;
  operatorName: string;
  operTime: string;
  beforeValue?: unknown;
  afterValue?: unknown;
}

export interface TaskDetail extends TaskVO {
  priceAdjusts: PriceAdjustVO[];
  auditLogs: AuditLogVO[];
}

export interface TaskQuery extends PageQuery {
  projectId?: number | string;
  roundId?: number | string;
  status: string;
  /** 逗号分隔的实际任务状态，供工作台的组合筛选使用 */
  statuses?: string;
  city: string;
  region: string;
  storeCode: string;
  visitorId?: number | string;
}

export interface PriceForm {
  newPrice: number;
  reason: string;
}

export interface PriceResult {
  /** false 表示进入审批 */
  applied: boolean;
  adjustId?: number | string;
}
