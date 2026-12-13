import request from '@/utils/request';
import { StoreForm, StoreQuery, StoreVO } from './types';
import { AxiosPromise } from 'axios';

// 查询门店列表
export function listStore(query: Partial<StoreQuery>): AxiosPromise<StoreVO[]> {
  return request({
    url: '/gs/store/list',
    method: 'get',
    params: query
  });
}

// 查询门店详细
export function getStore(storeId: string | number): AxiosPromise<StoreVO> {
  return request({
    url: '/gs/store/' + storeId,
    method: 'get'
  });
}

// 新增门店
export function addStore(data: StoreForm) {
  return request({
    url: '/gs/store',
    method: 'post',
    data
  });
}

// 修改门店
export function updateStore(data: StoreForm) {
  return request({
    url: '/gs/store',
    method: 'put',
    data
  });
}

// 删除门店（可批量）
export function delStore(storeIds: string | number | Array<string | number>) {
  return request({
    url: '/gs/store/' + storeIds,
    method: 'delete'
  });
}

// 启用或停用门店（0 启用、1 停用）
export function changeStoreStatus(storeId: string | number, status: string) {
  return request({
    url: '/gs/store/' + storeId + '/status',
    method: 'put',
    data: { status }
  });
}

// 导入地址、模板与导出路径（导入用上传组件，模板与导出走 proxy.download）
export const STORE_IMPORT_URL = '/gs/store/importData';
export const STORE_IMPORT_TEMPLATE = 'gs/store/importTemplate';
export const STORE_EXPORT = 'gs/store/export';
