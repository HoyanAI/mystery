import request from '@/utils/request';
import type { AxiosPromise } from 'axios';
import type {
  ExamAttemptQuery,
  ExamAttemptVO,
  ExamDraftForm,
  ExamMaterialInitForm,
  ExamMaterialVO,
  ExamPaperCreateForm,
  ExamPaperVO,
  ExamPartUrl,
  ExamQuestion,
  ExamScope,
  ExamStatsVO,
  ExamVersionVO
} from './types';

const base = (scope: ExamScope) => '/gs/exam/' + scope;

// 试卷列表：项目考试按项目查，通识考试只有一份
export function listExamPapers(scope: ExamScope, projectId?: number | string): AxiosPromise<ExamPaperVO[]> {
  return request({ url: base(scope) + '/papers', method: 'get', params: scope === 'project' ? { projectId } : undefined });
}

export function getExamPaper(scope: ExamScope, paperId: number | string): AxiosPromise<ExamPaperVO> {
  return request({ url: base(scope) + '/papers/' + paperId, method: 'get' });
}

export function addExamPaper(data: ExamPaperCreateForm): AxiosPromise<number | string> {
  return request({ url: base('project') + '/papers', method: 'post', data });
}

// 整份覆盖草稿
export function saveExamDraft(scope: ExamScope, paperId: number | string, data: ExamDraftForm) {
  return request({ url: base(scope) + '/papers/' + paperId + '/draft', method: 'put', data });
}

// 发布，返回版本号。失败原因是多行文本，由页面逐行显示
export function publishExamPaper(scope: ExamScope, paperId: number | string): AxiosPromise<number> {
  return request({ url: base(scope) + '/papers/' + paperId + '/publish', method: 'post', headers: { silentError: true } });
}

export function updateExamPaperStatus(scope: ExamScope, paperId: number | string, status: string) {
  return request({ url: base(scope) + '/papers/' + paperId + '/status', method: 'put', data: { status } });
}

export function delExamPaper(paperId: number | string) {
  return request({ url: base('project') + '/papers/' + paperId, method: 'delete' });
}

export function copyExamPaper(paperId: number | string, data: ExamPaperCreateForm): AxiosPromise<number | string> {
  return request({ url: base('project') + '/papers/' + paperId + '/copy', method: 'post', data });
}

export function listExamVersions(scope: ExamScope, paperId: number | string): AxiosPromise<ExamVersionVO[]> {
  return request({ url: base(scope) + '/papers/' + paperId + '/versions', method: 'get' });
}

// Excel 导题：只解析不保存。失败原因是多行文本，由页面显示
export function importExamQuestions(scope: ExamScope, file: File): AxiosPromise<ExamQuestion[]> {
  const data = new FormData();
  data.append('file', file);
  return request({ url: base(scope) + '/import-questions', method: 'post', data, headers: { silentError: true }, timeout: 0 });
}

export const examImportTemplatePath = (scope: ExamScope) => base(scope) + '/import-template';

export function listExamAttempts(scope: ExamScope, paperId: number | string, params: Partial<ExamAttemptQuery>) {
  return request<unknown, { rows: ExamAttemptVO[]; total: number }>({ url: base(scope) + '/papers/' + paperId + '/attempts', method: 'get', params });
}

// 未发布的试卷不要调用
export function getExamStats(scope: ExamScope, paperId: number | string, versionNo?: number): AxiosPromise<ExamStatsVO> {
  return request({ url: base(scope) + '/papers/' + paperId + '/stats', method: 'get', params: { versionNo } });
}

export function resetExamAttempts(scope: ExamScope, paperId: number | string, data: { visitorId: number | string; roundId?: number | string }) {
  return request({ url: base(scope) + '/papers/' + paperId + '/reset', method: 'post', data });
}

// ---- 培训材料（分片上传）
export function initExamMaterial(scope: ExamScope, paperId: number | string, data: ExamMaterialInitForm): AxiosPromise<ExamMaterialVO> {
  return request({ url: base(scope) + '/papers/' + paperId + '/materials', method: 'post', data });
}

export function getExamPartUrls(scope: ExamScope, materialId: number | string, partNumbers: number[]): AxiosPromise<ExamPartUrl[]> {
  return request({ url: base(scope) + '/materials/' + materialId + '/part-urls', method: 'post', data: { partNumbers }, headers: { repeatSubmit: false } });
}

export function completeExamMaterial(scope: ExamScope, materialId: number | string): AxiosPromise<ExamMaterialVO> {
  return request({ url: base(scope) + '/materials/' + materialId + '/complete', method: 'post' });
}

export function getExamMaterialUrl(scope: ExamScope, materialId: number | string): AxiosPromise<string> {
  return request({ url: base(scope) + '/materials/' + materialId + '/url', method: 'get' });
}

// 服务内相对地址：带令牌取成 Blob
export function fetchExamBlob(url: string, onProgress?: (e: { loaded: number; total?: number }) => void): Promise<Blob> {
  return request({ url, method: 'get', responseType: 'blob', timeout: 0, onDownloadProgress: onProgress }) as unknown as Promise<Blob>;
}
