export interface StoreVO extends BaseEntity {
  storeId: number | string;
  storeCode: string;
  storeName: string;
  province: string;
  city: string;
  /** 大区 */
  region: string;
  /** 小区 */
  subRegion: string;
  address: string;
  /** 0 启用、1 停用 */
  status: string;
  remark: string;
}

export interface StoreForm {
  storeId?: number | string;
  storeCode: string;
  storeName: string;
  province: string;
  city: string;
  region: string;
  subRegion: string;
  address: string;
  status: string;
  remark: string;
}

export interface StoreQuery extends PageQuery {
  storeCode: string;
  storeName: string;
  city: string;
  region: string;
  subRegion: string;
  status: string;
}
