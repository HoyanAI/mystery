export interface CandidateVO {
  visitorId: number | string;
  nickName: string;
  /** 仅派店选人时向可发送邀请的账号展示完整号码 */
  mobile: string;
  city: string;
  authStatus: string;
  completedCount: number;
  lastExecutedDate?: string;
  avgPrice?: string | number;
  lastAssignedTime?: string;
  visitedThisStore: boolean;
  repeatBlocked: boolean;
  repeatReason?: string;
}

export interface CandidateQuery extends PageQuery {
  taskId: number | string;
  city: string;
  keyword: string;
  authStatus: string;
}

export interface InviteForm {
  taskId: number | string;
  visitorIds: Array<number | string>;
}

export interface InviteResult {
  visitorId: number | string;
  success: boolean;
  message?: string;
}

export interface BatchInviteForm {
  roundId: number | string;
  taskIds: Array<number | string>;
  visitorId: number | string;
}

export interface BatchInviteResult {
  taskId: number | string;
  success: boolean;
  message?: string;
}

export interface InvitationVO {
  invitationId: number | string;
  taskId: number | string;
  visitorId: number | string;
  visitorName: string;
  status: string;
  sentTime?: string;
  expireTime?: string;
  respondTime?: string;
  blockedReason?: string;
  /** 空表示本轮没有考试 */
  examStatus?: string | null;
  examAttempts?: number;
}

export interface AdmissionVO {
  visitorId: number | string;
  visitorName: string;
  authStatus: string;
  passed: boolean;
  passedTime?: string;
  taskCount: number;
  /** manual 前台标记，exam 考试通过 */
  source?: string;
  examStatus?: string | null;
  examAttempts?: number;
}

export interface AdmissionForm {
  roundId: number | string;
  visitorId: number | string;
}
