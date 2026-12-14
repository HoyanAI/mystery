import { StatusMeta, statusMeta, toOptions } from '../visitor/status';

/** 项目状态：0 进行中、1 已归档 */
export const PROJECT_STATUS: Record<string, StatusMeta> = {
  '0': { label: '进行中', type: 'success' },
  '1': { label: '已归档', type: 'info' }
};

export const projectStatusOptions = toOptions(PROJECT_STATUS);
export { statusMeta };
