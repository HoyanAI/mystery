import request from '@/utils/request';
import { AxiosPromise } from 'axios';
import type { ReportDetail, ReportFileVO, ReportRound, ReportSummary, ReportTaskQuery, ReportTaskRow, ReportUrl, SummaryDimension } from './types';

export const REPORT_EXPORT = '/gs/report/export';
export const REPORT_EXPORT_TASKS = '/gs/report/export-tasks';

export function listReportRounds(): AxiosPromise<ReportRound[]> {
  return request({ url: '/gs/report/rounds', method: 'get' });
}

export function listReportTasks(params: ReportTaskQuery): Promise<{ rows: ReportTaskRow[]; total: number }> {
  return request({ url: '/gs/report/tasks', method: 'get', params }) as any;
}

export function getReportDetail(taskId: number | string, versionNo?: number): AxiosPromise<ReportDetail> {
  return request({ url: '/gs/report/tasks/' + taskId, method: 'get', params: { versionNo } });
}

export function getReportAttachmentUrl(id: number | string): AxiosPromise<ReportUrl> {
  return request({ url: '/gs/report/attachments/' + id + '/url', method: 'get', headers: { silentError: true } });
}

export function getReportSummary(roundId: number | string, dimension: SummaryDimension): AxiosPromise<ReportSummary> {
  return request({ url: '/gs/report/summary', method: 'get', params: { roundId, dimension } });
}

// 取二进制（本地模式的地址需要令牌）
// 返回 JSON 说明是后端的错误响应，读出 msg 抛出，不当文件显示
export async function fetchReportBlob(url: string): Promise<Blob> {
  const blob = (await request({ url, method: 'get', responseType: 'blob' })) as unknown as Blob;
  if (blob.type && blob.type.toLowerCase().includes('application/json')) {
    let msg = '无法获取文件';
    try {
      msg = JSON.parse(await blob.text()).msg || msg;
    } catch {
      /* 保持默认 */
    }
    throw new Error(msg);
  }
  return blob;
}

// ---- 上传的报告（员工） ----
export function listReportFiles(taskId: number | string): AxiosPromise<ReportFileVO[]> {
  return request({ url: '/gs/report/files', method: 'get', params: { taskId } });
}

export function uploadReportFile(data: { taskId: number | string; title: string; file: File; fileId?: number | string }) {
  const form = new FormData();
  form.append('taskId', String(data.taskId));
  form.append('title', data.title);
  if (data.fileId !== undefined && data.fileId !== null && data.fileId !== '') form.append('fileId', String(data.fileId));
  form.append('file', data.file);
  return request({ url: '/gs/report/files', method: 'post', data: form, headers: { 'Content-Type': 'multipart/form-data' } });
}

export function publishReportFile(fileId: number | string) {
  return request({ url: '/gs/report/files/' + fileId + '/publish', method: 'post' });
}

export function withdrawReportFile(fileId: number | string) {
  return request({ url: '/gs/report/files/' + fileId + '/withdraw', method: 'post' });
}

export function getReportFileUrl(fileId: number | string, versionNo?: number): AxiosPromise<ReportUrl> {
  return request({ url: '/gs/report/files/' + fileId + '/url', method: 'get', params: { versionNo }, headers: { silentError: true } });
}
