import request from '@/utils/request';
import { PriceForm, PriceResult, TaskDetail, TaskQuery, TaskVO } from './types';
import { AxiosPromise } from 'axios';

// 任务列表
export function listTask(query: Partial<TaskQuery>): AxiosPromise<TaskVO[]> {
  return request({ url: '/gs/task/list', method: 'get', params: query });
}

export function getPendingPriceCount(query: Partial<TaskQuery>) {
  return request<unknown, { data: number | string }>({
    url: '/gs/task/pending-price-count', method: 'get', params: query
  });
}

export function getTaskStatusCounts(projectId: string | number, roundId?: string | number, dispatchProgress?: boolean) {
  return request<unknown, { data: Record<string, number | string> }>({
    url: '/gs/task/status-counts', method: 'get', params: { projectId, roundId, dispatchProgress }
  });
}

// 任务详情（含调价记录与审计日志）
export function getTask(taskId: string | number): AxiosPromise<TaskDetail> {
  return request({ url: '/gs/task/' + taskId, method: 'get' });
}

// 调价
export function adjustTaskPrice(taskId: string | number, data: PriceForm): AxiosPromise<PriceResult> {
  return request({ url: '/gs/task/' + taskId + '/price', method: 'post', data });
}

// 审批通过
export function approvePrice(adjustId: string | number, remark: string) {
  return request({ url: '/gs/task/price/' + adjustId + '/approve', method: 'post', data: { remark } });
}

// 审批驳回
export function rejectPrice(adjustId: string | number, remark: string) {
  return request({ url: '/gs/task/price/' + adjustId + '/reject', method: 'post', data: { remark } });
}

// 取消
export function cancelTask(taskId: string | number, reason: string) {
  return request({ url: '/gs/task/' + taskId + '/cancel', method: 'post', data: { reason } });
}

// 撤回
export function withdrawTask(taskId: string | number, reason: string) {
  return request({ url: '/gs/task/' + taskId + '/withdraw', method: 'post', data: { reason } });
}
