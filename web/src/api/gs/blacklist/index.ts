import request from '@/utils/request';
import { BlacklistForm, BlacklistQuery, BlacklistVO } from './types';
import { AxiosPromise } from 'axios';

// 查询平台黑名单列表
export function listBlacklist(query: BlacklistQuery): AxiosPromise<BlacklistVO[]> {
  return request({
    url: '/gs/blacklist/list',
    method: 'get',
    params: query
  });
}

// 拉黑（按访问员或按身份证号）
export function addBlacklist(data: BlacklistForm) {
  return request({
    url: '/gs/blacklist',
    method: 'post',
    data: data
  });
}

// 解除拉黑
export function releaseBlacklist(blacklistId: string | number, reason: string) {
  return request({
    url: '/gs/blacklist/' + blacklistId + '/release',
    method: 'post',
    data: { reason }
  });
}
