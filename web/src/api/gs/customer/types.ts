import type { StoreQuery, StoreVO } from '@/api/gs/store/types';

export interface CustomerVO extends BaseEntity {
  userId: number | string;
  userName: string;
  nickName: string;
  phonenumber: string;
  email: string;
  /** main 总账号、sub 子账号 */
  accountKind: string;
  /** 0 否、1 是 */
  audioAllowed: string;
  attachmentAllowed: string;
  appealAllowed: string;
  storeCount: number;
  /** 0 正常、1 停用 */
  status: string;
  /** 详情接口返回：已授权门店编号 */
  storeIds?: Array<number | string>;
}

export interface CustomerForm {
  userId?: number | string;
  userName: string;
  nickName: string;
  password: string;
  phonenumber: string;
  email: string;
  accountKind: string;
  audioAllowed: string;
  attachmentAllowed: string;
  appealAllowed: string;
}

export interface CustomerQuery extends PageQuery {
  userName: string;
  nickName: string;
  phonenumber: string;
  status: string;
}

/** add 追加、remove 移除、replace 覆盖 */
export type AuthorizeMode = 'add' | 'remove' | 'replace';

export type StoreOption = Pick<StoreVO, 'storeId' | 'storeCode' | 'storeName' | 'city' | 'region' | 'subRegion'>;
export type StoreOptionQuery = PageQuery & Pick<StoreQuery, 'storeCode' | 'storeName' | 'city'>;

export interface AuthorizeForm {
  userIds: Array<number | string>;
  storeIds: Array<number | string>;
  mode: AuthorizeMode;
}
