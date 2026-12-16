import request from '@/utils/request';
import { AxiosPromise } from 'axios';
import type {
  BatchForm,
  BatchQuery,
  BatchVO,
  CompensationForm,
  CompensationTaskOption,
  SettlementItemQuery,
  SettlementItemVO,
  SettlementOptionQuery,
  SettlementPending,
  SettlementRoundOption,
  SettlementVisitorOption
} from './types';

export const settlementBatchExportUrl = (batchId: number | string) => '/gs/settlement/batches/' + batchId + '/export';

export function listSettlementItems(query: Partial<SettlementItemQuery>): AxiosPromise<SettlementItemVO[]> {
  return request({ url: '/gs/settlement/items', method: 'get', params: query });
}

export function listSettlementRoundOptions(query: SettlementOptionQuery): AxiosPromise<SettlementRoundOption[]> {
  return request({ url: '/gs/settlement/items/roundOptions', method: 'get', params: query });
}

export function listSettlementVisitorOptions(query: SettlementOptionQuery & { roundId?: number | string }): AxiosPromise<SettlementVisitorOption[]> {
  return request({ url: '/gs/settlement/items/visitorOptions', method: 'get', params: query });
}

export function listCompensationRoundOptions(query: SettlementOptionQuery): AxiosPromise<SettlementRoundOption[]> {
  return request({ url: '/gs/settlement/compensations/roundOptions', method: 'get', params: query });
}

export function listCompensationTaskOptions(query: SettlementOptionQuery & { roundId: number | string }): AxiosPromise<CompensationTaskOption[]> {
  return request({ url: '/gs/settlement/compensations/taskOptions', method: 'get', params: query });
}

export function listCompensationVisitorOptions(query: SettlementOptionQuery & { taskId: number | string }): AxiosPromise<SettlementVisitorOption[]> {
  return request({ url: '/gs/settlement/compensations/visitorOptions', method: 'get', params: query });
}

// 生成工资表前的预览：待结算条目数与金额
export function getSettlementPending(roundId?: number | string): AxiosPromise<SettlementPending> {
  return request({ url: '/gs/settlement/pending', method: 'get', params: { roundId } });
}

export function addCompensation(data: CompensationForm) {
  return request({ url: '/gs/settlement/compensations', method: 'post', data });
}

export function delCompensation(itemId: number | string) {
  return request({ url: '/gs/settlement/compensations/' + itemId, method: 'delete' });
}

export function createBatch(data: BatchForm): AxiosPromise<BatchVO> {
  return request({ url: '/gs/settlement/batches', method: 'post', data });
}

export function listBatches(query: Partial<BatchQuery>): AxiosPromise<BatchVO[]> {
  return request({ url: '/gs/settlement/batches', method: 'get', params: query });
}

export function getBatch(batchId: number | string): AxiosPromise<BatchVO> {
  return request({ url: '/gs/settlement/batches/' + batchId, method: 'get' });
}
