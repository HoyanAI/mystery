import request from '@/utils/request';
import type {
  AdmissionForm,
  AdmissionVO,
  BatchInviteForm,
  BatchInviteResult,
  CandidateQuery,
  CandidateVO,
  InvitationVO,
  InviteForm,
  InviteResult
} from './types';
import { AxiosPromise } from 'axios';
import type { OptionPage, OptionQuery, RoundOptionVO } from '../round/types';
import type { TaskVO } from '../task/types';

export function listDispatchRoundOptions(params: OptionQuery) {
  return request<unknown, OptionPage<RoundOptionVO>>({ url: '/gs/dispatch/round-options', method: 'get', params });
}

export function listDispatchTasks(
  params: PageQuery & { roundId: string | number; onlyUnassigned?: boolean; stage?: string; city?: string; keyword?: string }
) {
  return request<unknown, { rows: TaskVO[]; total: number; stageCounts?: Record<string, number> }>({
    url: '/gs/dispatch/tasks',
    method: 'get',
    params
  });
}

// 候选访问员（分页）
export function listCandidates(query: Partial<CandidateQuery>) {
  return request<unknown, { rows: CandidateVO[]; total: number }>({ url: '/gs/dispatch/candidates', method: 'get', params: query });
}

// 发送邀请
export function inviteVisitors(data: InviteForm): AxiosPromise<InviteResult[]> {
  return request({ url: '/gs/dispatch/invite', method: 'post', data });
}

export function batchInvite(data: BatchInviteForm): AxiosPromise<BatchInviteResult[]> {
  return request({ url: '/gs/dispatch/batch-invite', method: 'post', data });
}

// 任务的邀请列表
export function listInvitations(taskId: string | number): AxiosPromise<InvitationVO[]> {
  return request({ url: '/gs/dispatch/invitations', method: 'get', params: { taskId } });
}

// 确认承接人
export function selectInvitation(invitationId: string | number) {
  return request({ url: '/gs/dispatch/invitations/' + invitationId + '/select', method: 'post' });
}

// 撤销邀请
export function revokeInvitation(invitationId: string | number) {
  return request({ url: '/gs/dispatch/invitations/' + invitationId + '/revoke', method: 'post' });
}

// 本轮承接人与准入状态
export function listAdmissions(roundId: string | number): AxiosPromise<AdmissionVO[]> {
  return request({ url: '/gs/dispatch/admissions', method: 'get', params: { roundId } });
}

// 手工标记准入通过
export function markAdmission(data: AdmissionForm) {
  return request({ url: '/gs/dispatch/admissions', method: 'post', data });
}
