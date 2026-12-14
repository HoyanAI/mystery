export interface MailVO {
  mailId: number | string;
  toAddress: string;
  subject: string;
  bizType: string;
  bizId?: number | string;
  /** sent、mocked、failed */
  status: string;
  error?: string;
  sendTime: string;
}

export interface MailQuery extends PageQuery {
  bizType: string;
  status: string;
  toAddress: string;
}
