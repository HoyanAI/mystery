/** 任务状态 */
export type TaskStatus = 'unassigned' | 'gated' | 'ready' | 'doing' | 'scoring' | 'rescoring' | 'qc' | 'returned' | 'released' | 'cancelled';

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
  /** 项目详情的派店进度，保留 status 供原任务操作判断。 */
  dispatchStage?: TaskStatus | 'awaiting_reply' | 'awaiting_selection';
  pendingInviteCount?: number;
  acceptedInviteCount?: number;
  gateReason?: string;
  canAdmit?: boolean;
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
  /** 仅查询当前用户可审批的调价任务，独立于执行状态。 */
  pendingPriceApproval?: boolean;
  status: string;
  dispatchProgress?: boolean;
  /** 逗号分隔，启用派店进度时按 dispatchStage 筛选，否则按任务状态筛选。 */
  statuses?: string;
  city: string;
  region: string;
  storeCode: string;
  keyword?: string;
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
