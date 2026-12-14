import request from '@/utils/request';
import { TenantConfig } from './types';
import { AxiosPromise } from 'axios';

// 查询租户配置
export function getTenantConfig(): AxiosPromise<TenantConfig> {
  return request({ url: '/gs/config', method: 'get' });
}

// 保存租户配置（只影响之后发布的轮次）
export function saveTenantConfig(data: TenantConfig) {
  return request({ url: '/gs/config', method: 'put', data });
}
