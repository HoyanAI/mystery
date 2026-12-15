import request from '@/utils/request';
import { AuthorizeForm, CustomerForm, CustomerQuery, CustomerVO, StoreOption, StoreOptionQuery } from './types';
import { AxiosPromise } from 'axios';

// 查询客户账号列表
export function listCustomer(query: Partial<CustomerQuery>): AxiosPromise<CustomerVO[]> {
  return request({
    url: '/gs/customer/list',
    method: 'get',
    params: query
  });
}

// 查询客户账号详细
export function getCustomer(userId: string | number): AxiosPromise<CustomerVO> {
  return request({
    url: '/gs/customer/' + userId,
    method: 'get'
  });
}

// 新增客户账号
export function addCustomer(data: CustomerForm) {
  return request({
    url: '/gs/customer',
    method: 'post',
    data
  });
}

// 修改客户账号（不含用户名和密码）
export function updateCustomer(data: CustomerForm) {
  return request({
    url: '/gs/customer',
    method: 'put',
    data
  });
}

// 启用或停用（0 正常、1 停用）
export function changeCustomerStatus(userId: string | number, status: string) {
  return request({
    url: '/gs/customer/' + userId + '/status',
    method: 'put',
    data: { status }
  });
}

// 重置密码
export function resetCustomerPwd(userId: string | number, password: string) {
  return request({
    url: '/gs/customer/' + userId + '/password',
    method: 'put',
    data: { password }
  });
}

// 授权回填只取门店编号，不要求查询客户详情
export function getCustomerStoreIds(userId: string | number): AxiosPromise<Array<string | number>> {
  return request({
    url: `/gs/customer/${userId}/storeIds`,
    method: 'get'
  });
}

// 服务端按当前品牌过滤，仅提供启用门店
export function listCustomerStoreOptions(query: StoreOptionQuery): AxiosPromise<StoreOption[]> {
  return request({
    url: '/gs/customer/storeOptions',
    method: 'get',
    params: query
  });
}

// 批量门店授权
export function authorizeStores(data: AuthorizeForm) {
  return request({
    url: '/gs/customer/stores',
    method: 'put',
    data
  });
}
