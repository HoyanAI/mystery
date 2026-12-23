import request from '@/utils/request';
import {
  PublishImpact,
  PublishResult,
  QuestionnaireCloneForm,
  QuestionnaireDetail,
  QuestionnaireForm,
  QuestionnaireQuery,
  QuestionnaireVO,
  TrialResult,
  VersionDetail,
  VersionVO
} from './types';
import { AxiosPromise } from 'axios';

interface DraftSaveOptions {
  allowImmediateRetry?: boolean;
}

function draftSaveHeaders(silent: boolean, options?: DraftSaveOptions) {
  if (options?.allowImmediateRetry) {
    return silent ? { repeatSubmit: false, silentError: true } : { repeatSubmit: false };
  }
  return silent ? { silentError: true } : undefined;
}

// 问卷列表（按项目、名称、状态）
export function listQuestionnaire(query: Partial<QuestionnaireQuery>): AxiosPromise<QuestionnaireVO[]> {
  return request({
    url: '/gs/questionnaire/list',
    method: 'get',
    params: query
  });
}

// 问卷详情（含草稿结构）
export function getQuestionnaire(id: string | number): AxiosPromise<QuestionnaireDetail> {
  return request({
    url: '/gs/questionnaire/' + id,
    method: 'get'
  });
}

// 新增问卷，返回问卷编号
export function addQuestionnaire(data: QuestionnaireForm): AxiosPromise<number | string> {
  return request({
    url: '/gs/questionnaire',
    method: 'post',
    data
  });
}

// 修改名称与计分模式
export function updateQuestionnaire(data: QuestionnaireForm, silent = false, options?: DraftSaveOptions) {
  return request({
    url: '/gs/questionnaire',
    method: 'put',
    headers: draftSaveHeaders(silent, options),
    data
  });
}

// 保存草稿结构
export function saveQuestionnaireDraft(id: string | number, schema: unknown, silent = false, options?: DraftSaveOptions) {
  return request({
    url: '/gs/questionnaire/' + id + '/draft',
    method: 'put',
    headers: draftSaveHeaders(silent, options),
    data: { schema }
  });
}

// 试填：用草稿计分
export function trialQuestionnaire(id: string | number, answers: Record<string, unknown>): AxiosPromise<TrialResult> {
  return request({
    url: '/gs/questionnaire/' + id + '/trial',
    method: 'post',
    data: { answers }
  });
}

export function getPublishImpact(id: string | number): AxiosPromise<PublishImpact> {
  return request({
    url: '/gs/questionnaire/' + id + '/publishImpact',
    method: 'get'
  });
}

// 检查并发布
export function publishQuestionnaire(id: string | number, versionName?: string): AxiosPromise<PublishResult> {
  return request({
    url: '/gs/questionnaire/' + id + '/publish',
    method: 'post',
    params: { versionName: versionName?.trim() || undefined }
  });
}

// 版本列表
export function listQuestionnaireVersions(id: string | number): AxiosPromise<VersionVO[]> {
  return request({
    url: '/gs/questionnaire/' + id + '/versions',
    method: 'get'
  });
}

// 版本详情：渲染结构与题目表
export function getQuestionnaireVersion(versionId: string | number): AxiosPromise<VersionDetail> {
  return request({
    url: '/gs/questionnaire/version/' + versionId,
    method: 'get'
  });
}

// 版本停用与恢复（0 可用、1 停用）
export function changeVersionStatus(versionId: string | number, status: string) {
  return request({
    url: '/gs/questionnaire/version/' + versionId + '/status',
    method: 'put',
    data: { status }
  });
}

// 克隆草稿为新问卷，返回新问卷编号
export function cloneQuestionnaire(id: string | number, data: QuestionnaireCloneForm): AxiosPromise<number | string> {
  return request({
    url: '/gs/questionnaire/' + id + '/clone',
    method: 'post',
    data
  });
}

// 启用与停用（0 启用、1 停用）
export function changeQuestionnaireStatus(id: string | number, status: string) {
  return request({
    url: '/gs/questionnaire/' + id + '/status',
    method: 'put',
    data: { status }
  });
}

// 删除问卷（可批量；从未发布的才能删）
export function delQuestionnaire(ids: string | number | Array<string | number>) {
  return request({
    url: '/gs/questionnaire/' + ids,
    method: 'delete'
  });
}

// 导入题目：上传用上传组件（multipart，字段名 file），模板走 proxy.download
export const questionnaireImportUrl = (id: string | number) => '/gs/questionnaire/' + id + '/importQuestions';
export const QUESTIONNAIRE_IMPORT_TEMPLATE = 'gs/questionnaire/importTemplate';
