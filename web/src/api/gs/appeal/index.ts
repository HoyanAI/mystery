import request from '@/utils/request';
import { AxiosPromise } from 'axios';
import type { AppealAdjustBody, AppealDetail, AppealPreview, AppealQuery, AppealRow, AppealVo } from './types';
import type { OptionPage, OptionQuery, RoundOptionVO } from '../round/types';

export function listAppealRoundOptions(params: OptionQuery) {
  return request<unknown, OptionPage<RoundOptionVO>>({ url: '/gs/appeal/round-options', method: 'get', params });
}

export function listAppeals(params: AppealQuery): Promise<{ rows: AppealRow[]; total: number }> {
  return request({ url: '/gs/appeal/list', method: 'get', params }) as any;
}

export function getAppeal(id: number | string): AxiosPromise<AppealDetail> {
  return request({ url: '/gs/appeal/' + id, method: 'get' });
}

/** 发起申诉，data 为申诉对象 */
export function submitAppeal(data: { taskId: number | string; content: string }): AxiosPromise<AppealVo> {
  return request({ url: '/gs/appeal', method: 'post', data });
}

const post = (id: number | string, action: string, data?: unknown) => request({ url: `/gs/appeal/${id}/${action}`, method: 'post', data });

export const withdrawAppeal = (id: number | string) => post(id, 'withdraw');
export const confirmAppeal = (id: number | string) => post(id, 'confirm');
export const acceptAppeal = (id: number | string) => post(id, 'accept');
export const checkAppeal = (id: number | string, note: string) => post(id, 'check', { note });
export const rejectAppeal = (id: number | string, note: string) => post(id, 'reject', { note });
export const closeAppeal = (id: number | string, reason: string) => post(id, 'close', { reason });
export const adjustAppeal = (id: number | string, data: AppealAdjustBody) => post(id, 'adjust', data);

export function previewAppeal(id: number | string, data: AppealAdjustBody): AxiosPromise<AppealPreview> {
  return request({ url: `/gs/appeal/${id}/preview`, method: 'post', data });
}
