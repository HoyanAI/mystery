import request from '@/utils/request';
import { VisitorQuery, VisitorStatusResult, VisitorVO } from './types';
import { AxiosPromise } from 'axios';

// 查询访问员列表
export function listVisitor(query: VisitorQuery): AxiosPromise<VisitorVO[]> {
  return request({
    url: '/gs/visitor/list',
    method: 'get',
    params: query
  });
}

// 查询访问员详细
export function getVisitor(visitorId: string | number): AxiosPromise<VisitorVO> {
  return request({
    url: '/gs/visitor/' + visitorId,
    method: 'get'
  });
}

// 认证审核通过
export function approveVisitor(visitorId: string | number) {
  return request({
    url: '/gs/visitor/' + visitorId + '/approve',
    method: 'post'
  });
}

// 认证审核驳回
export function rejectVisitor(visitorId: string | number, reason: string) {
  return request({
    url: '/gs/visitor/' + visitorId + '/reject',
    method: 'post',
    data: { reason }
  });
}

// 停用或启用访问员（0 正常、1 停用）
export function changeVisitorStatus(
  visitorId: string | number,
  status: string,
  confirmReturnedTasks = false
): AxiosPromise<VisitorStatusResult> {
  return request({
    url: '/gs/visitor/' + visitorId + '/status',
    method: 'put',
    data: { status, confirmReturnedTasks }
  });
}
