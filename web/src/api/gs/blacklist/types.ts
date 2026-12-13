export interface BlacklistVO extends BaseEntity {
  blacklistId: number | string;
  realName: string;
  /** 后端已按权限打码 */
  idCard: string;
  visitorId: number | string;
  reason: string;
  /** 0 生效、1 已解除 */
  status: string;
  releaseBy: number | string;
  releaseByName: string;
  releaseTime: string;
  releaseReason: string;
}

export interface BlacklistForm {
  visitorId?: number | string;
  idCard?: string;
  realName?: string;
  reason: string;
}

export interface BlacklistQuery extends PageQuery {
  realName: string;
  status: string;
}
