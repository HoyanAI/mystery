export type SettlementKind = 'task' | 'compensation';
export type SettlementStatus = 'pending' | 'exported';

export interface SettlementItemVO {
  itemId: number | string;
  kind: SettlementKind | string;
  taskId: number | string;
  roundId: number | string;
  roundName: string;
  storeCode: string;
  storeName: string;
  visitorId: number | string;
  visitorName: string;
  /** 后端已打码 */
  mobile: string;
  amount: number | string;
  status: SettlementStatus | string;
  batchId?: number | string;
  batchNo?: string;
  exportedTime?: string;
  reason?: string;
  createTime: string;
}

export interface SettlementItemQuery extends PageQuery {
  roundId?: number | string;
  visitorId?: number | string;
  status?: string;
  kind?: string;
}

export interface SettlementPending {
  itemCount: number;
  visitorCount: number;
  totalAmount: number | string;
}

export interface CompensationForm {
  taskId?: number | string;
  visitorId?: number | string;
  amount?: number;
  reason: string;
}

export interface SettlementOptionQuery extends PageQuery {
  keyword?: string;
}

export interface SettlementRoundOption {
  roundId: number | string;
  roundName: string;
}

export interface SettlementVisitorOption {
  visitorId: number | string;
  visitorName: string;
}

export interface CompensationTaskOption {
  taskId: number | string;
  storeCode: string;
  storeName: string;
  visitorId?: number | string;
  visitorName?: string;
}

export interface BatchForm {
  roundId?: number | string;
  remark?: string;
}

export interface BatchVisitorRow {
  visitorId: number | string;
  visitorName: string;
  mobile: string;
  itemCount: number;
  taskAmount: number | string;
  compensationAmount: number | string;
  total: number | string;
}

export interface BatchVO {
  batchId: number | string;
  batchNo: string;
  roundId?: number | string;
  roundName?: string;
  itemCount: number;
  visitorCount: number;
  totalAmount: number | string;
  createBy?: number | string;
  createByName?: string;
  createTime: string;
  remark?: string;
  visitors?: BatchVisitorRow[];
}

export interface BatchQuery extends PageQuery {
  batchNo?: string;
  roundId?: number | string;
  beginTime?: string;
  endTime?: string;
}
