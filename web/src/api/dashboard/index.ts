import request from '@/utils/request';
import type { AxiosPromise } from 'axios';
import type { DashboardOverviewVO } from './types';

/**
 * 首页概览（系统级统计）
 */
export function fetchOverview(): AxiosPromise<DashboardOverviewVO> {
  return request({
    url: '/dashboard/overview',
    method: 'get'
  });
}
