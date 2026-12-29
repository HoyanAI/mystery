export interface ProjectVO extends BaseEntity {
  projectId: number | string;
  projectName: string;
  contractInfo: string;
  /** 0 进行中、1 已归档 */
  status: string;
  remark: string;
  /** 仅在请求项目进度且拥有对应查看权限时返回；0 表示无记录 */
  runningRoundCount?: number | string | null;
  releasedTaskCount?: number | string | null;
  taskCount?: number | string | null;
}

export interface ProjectForm {
  projectId?: number | string;
  projectName: string;
  contractInfo: string;
  status: string;
  remark: string;
}

export interface ProjectQuery extends PageQuery {
  projectName: string;
  status: string;
  includeProgress?: boolean;
}
