export interface VisitorVO extends BaseEntity {
  visitorId: number | string;
  mobile: string;
  nickName: string;
  realName: string;
  /** 后端已按权限打码 */
  idCard: string;
  city: string;
  /** registered 已注册、pending 待审核、verified 已认证、rejected 已驳回 */
  authStatus: string;
  /** 0 正常、1 停用、2 已拉黑 */
  status: string;
  commitmentVersion: string;
  commitmentSignedTime: string;
  authSubmitTime: string;
  authReviewBy: number | string;
  authReviewByName: string;
  authReviewTime: string;
  authRejectReason: string;
  completedCount: number;
  returnedCount: number;
  withdrawnCount: number;
  abandonedCount: number;
  lastExecutedDate: string;
  loginDate: string;
  /** 通识考试通过时间 */
  examPassedTime?: string;
}

export interface VisitorQuery extends PageQuery {
  mobile: string;
  realName: string;
  city: string;
  authStatus: string;
  status: string;
}

export interface VisitorReasonForm {
  reason: string;
}

export interface VisitorStatusForm {
  status: string;
}
export interface VisitorStatusResult {
  confirmationRequired: boolean;
  returnedTaskCount: number | string;
  remainingTaskCount: number | string;
  remainingInvitationCount: number | string;
  cleanupCheckFailed: boolean;
}
