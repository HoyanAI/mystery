import request from '@/utils/request';
import { RoundForm, RoundQuery, RoundStoreAddForm, RoundStoreVO, RoundVO } from './types';
import { AxiosPromise } from 'axios';
import type { OptionPage, OptionQuery, RoundExamOptionVO, RoundProjectOptionVO } from './types';
import type { StoreQuery, StoreVO } from '../store/types';

export function listRoundProjectOptions(params: OptionQuery) {
  return request<unknown, OptionPage<RoundProjectOptionVO>>({ url: '/gs/round/project-options', method: 'get', params });
}

export function listRoundFormProjectOptions(params: OptionQuery) {
  return request<unknown, OptionPage<RoundProjectOptionVO>>({ url: '/gs/round/form-project-options', method: 'get', params });
}

// 轮次列表
export function listRound(query: Partial<RoundQuery>): AxiosPromise<RoundVO[]> {
  return request({ url: '/gs/round/list', method: 'get', params: query });
}

// 轮次详情
export function getRound(roundId: string | number): AxiosPromise<RoundVO> {
  return request({ url: '/gs/round/' + roundId, method: 'get' });
}

// 新增轮次
export function addRound(data: RoundForm) {
  return request<unknown, { data: string | number }>({ url: '/gs/round', method: 'post', data });
}

// 修改轮次（仅草稿）
export function updateRound(data: RoundForm) {
  return request({ url: '/gs/round', method: 'put', data });
}

// 删除轮次（仅草稿）
export function delRound(roundIds: string | number | Array<string | number>) {
  return request({ url: '/gs/round/' + roundIds, method: 'delete' });
}

// 发布：按名单生成任务
export function publishRound(roundId: string | number) {
  return request({ url: '/gs/round/' + roundId + '/publish', method: 'post' });
}

// 执行中 -> 收尾中
export function closingRound(roundId: string | number) {
  return request({ url: '/gs/round/' + roundId + '/closing', method: 'put' });
}

// 收尾中 -> 已完结
export function finishRound(roundId: string | number) {
  // silentError：失败原因是多行文本，由页面用对话框逐行显示，拦截器不再弹提示
  return request({ url: '/gs/round/' + roundId + '/finish', method: 'put', headers: { silentError: true } });
}

// 当轮名单
export function listRoundStores(roundId: string | number): AxiosPromise<RoundStoreVO[]> {
  return request({ url: '/gs/round/' + roundId + '/stores', method: 'get' });
}

export function listRoundStoreCandidates(roundId: string | number, params: Partial<StoreQuery> & { all?: boolean }) {
  return request<unknown, OptionPage<StoreVO>>({ url: '/gs/round/' + roundId + '/store-candidates', method: 'get', params });
}

export function updateRoundStorePrices(roundId: string | number, data: RoundStoreAddForm) {
  return request({ url: '/gs/round/' + roundId + '/stores/prices', method: 'put', data });
}

// 手工加入名单（执行中的轮次为增补，直接生成任务）
export function addRoundStores(roundId: string | number, data: RoundStoreAddForm) {
  return request({ url: '/gs/round/' + roundId + '/stores', method: 'post', data });
}

// 从名单删除（仅草稿）
export function delRoundStores(roundId: string | number, ids: string | number | Array<string | number>) {
  return request({ url: '/gs/round/' + roundId + '/stores/' + ids, method: 'delete' });
}

// 名单导入：上传用上传组件（multipart，字段 file 与 mode）
export const roundStoresImportUrl = (roundId: string | number) => '/gs/round/' + roundId + '/stores/import';

// 项目下可选的考试试卷版本
export function listRoundExamOptions(projectId: string | number): AxiosPromise<RoundExamOptionVO[]> {
  return request({ url: '/gs/round/exam-options', method: 'get', params: { projectId } });
}

// 执行中、收尾中的轮次换考试版本；null 表示不使用考试，由前台手工标记准入
export function changeRoundExam(roundId: string | number, examVersionId: string | number | null) {
  return request({ url: '/gs/round/' + roundId + '/exam', method: 'put', data: { examVersionId } });
}
