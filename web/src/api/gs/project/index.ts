import request from '@/utils/request';
import { ProjectForm, ProjectQuery, ProjectVO } from './types';
import { AxiosPromise } from 'axios';

// 查询项目列表
export function listProject(query: Partial<ProjectQuery>): AxiosPromise<ProjectVO[]> {
  return request({
    url: '/gs/project/list',
    method: 'get',
    params: query
  });
}

// 查询项目详细
export function getProject(projectId: string | number): AxiosPromise<ProjectVO> {
  return request({
    url: '/gs/project/' + projectId,
    method: 'get'
  });
}

// 新增项目
export function addProject(data: ProjectForm) {
  return request({
    url: '/gs/project',
    method: 'post',
    data
  });
}

// 修改项目
export function updateProject(data: ProjectForm) {
  return request({
    url: '/gs/project',
    method: 'put',
    data
  });
}

// 归档与恢复（0 进行中、1 已归档）
export function changeProjectStatus(projectId: string | number, status: string) {
  return request({
    url: '/gs/project/' + projectId + '/status',
    method: 'put',
    data: { status }
  });
}

// 删除项目（可批量；项目下有问卷时不能删）
export function delProject(projectIds: string | number | Array<string | number>) {
  return request({
    url: '/gs/project/' + projectIds,
    method: 'delete'
  });
}
