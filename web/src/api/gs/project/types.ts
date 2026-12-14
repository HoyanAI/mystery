export interface ProjectVO extends BaseEntity {
  projectId: number | string;
  projectName: string;
  contractInfo: string;
  /** 0 进行中、1 已归档 */
  status: string;
  remark: string;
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
}
