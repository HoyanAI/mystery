import request from '@/utils/request';
import { AxiosPromise } from 'axios';
import type { OptionPage, OptionQuery, RoundOptionVO } from '../round/types';
import { BatchReleaseResult, JudgementItem, ReportVersionVO, ReviewActionResult, ReviewDetail, ReviewQuery, ReviewSubmission, ReviewTaskVO } from './types';

export function getPendingReturnCount(): AxiosPromise<number> {
  return request({ url: '/gs/review/pending-return-count', method: 'get', headers: { silentError: true } });
}

// 审核列表
export function listReviewTasks(query: Partial<ReviewQuery>): AxiosPromise<ReviewTaskVO[]> {
  return request({ url: '/gs/review/tasks', method: 'get', params: query });
}

export function listReviewRoundOptions(params: OptionQuery) {
  return request<unknown, OptionPage<RoundOptionVO>>({ url: '/gs/review/round-options', method: 'get', params });
}

// 审核详情
export function getReviewTask(taskId: string | number): AxiosPromise<ReviewDetail> {
  return request({ url: '/gs/review/tasks/' + taskId, method: 'get' });
}

export function getReviewDraft(taskId: string | number): AxiosPromise<ReviewDetail | null> {
  return request({ url: '/gs/review/tasks/' + taskId, method: 'get', params: { draft: true } });
}

export function listReviewSubmissions(taskId: string | number): AxiosPromise<ReviewSubmission[]> {
  return request({ url: '/gs/review/tasks/' + taskId + '/submissions', method: 'get', headers: { silentError: true } });
}

// 保存判定（返回最新详情）
export function saveJudgements(taskId: string | number, step: string, items: JudgementItem[]): AxiosPromise<ReviewDetail> {
  return request({ url: '/gs/review/tasks/' + taskId + '/judgements', method: 'put', data: { step, items } });
}

// 通过
export function passReview(taskId: string | number, step: string): AxiosPromise<ReviewActionResult> {
  return request({ url: '/gs/review/tasks/' + taskId + '/pass', method: 'post', data: { step } });
}

// 退回
export function returnReview(taskId: string | number, step: string, target: string, reason: string, questionKeys?: string[]): AxiosPromise<ReviewActionResult> {
  return request({ url: '/gs/review/tasks/' + taskId + '/return', method: 'post', data: { step, target, reason, questionKeys } });
}

// QC 放行
export function releaseReview(taskId: string | number, step: string): AxiosPromise<ReviewActionResult> {
  return request({ url: '/gs/review/tasks/' + taskId + '/release', method: 'post', data: { step } });
}

// 批量放行未抽中
export function releaseBatch(roundId: string | number): AxiosPromise<BatchReleaseResult> {
  return request({ url: '/gs/review/release-batch', method: 'post', data: { roundId } });
}

// 报告版本
export function listReviewReports(taskId: string | number): AxiosPromise<ReportVersionVO[]> {
  return request({ url: '/gs/review/tasks/' + taskId + '/reports', method: 'get' });
}

// 取附件二进制（本地模式的预览地址需要令牌）
export function fetchAttachmentBlob(url: string, silentError = false): Promise<Blob> {
  return request({
    url,
    method: 'get',
    responseType: 'blob',
    headers: silentError ? { silentError: true } : undefined
  }) as unknown as Promise<Blob>;
}
