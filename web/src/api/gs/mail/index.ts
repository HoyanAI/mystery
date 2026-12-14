import request from '@/utils/request';
import { MailQuery, MailVO } from './types';
import { AxiosPromise } from 'axios';

// 邮件记录
export function listMail(query: Partial<MailQuery>): AxiosPromise<MailVO[]> {
  return request({ url: '/gs/mail/list', method: 'get', params: query });
}
