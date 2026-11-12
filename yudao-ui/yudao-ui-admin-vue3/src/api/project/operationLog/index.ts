import request from '@/config/axios'

export type ProjectOperationLogObjectCode =
  | 'project_product_outbound'
  | 'project_delivery_signoff'
  | 'project_cost_apply'
  | 'project_material_requisition'
  | 'project_plan_approval'
  | 'project_work_report'

export interface ProjectOperationLogObjectPageReqVO {
  pageNo: number
  pageSize: number
  projectId?: string | number
  objectCode: ProjectOperationLogObjectCode
  bizId: string | number
}

export type ProjectOperationLogPageReqVO = ProjectOperationLogObjectPageReqVO

export interface ProjectOperationLogProjectPageReqVO {
  pageNo: number
  pageSize: number
  projectId: string | number
}

export interface ProjectOperationLogContractPageReqVO {
  pageNo: number
  pageSize: number
  contractId: string | number
}

export interface ProjectOperationLogVO {
  projectName?: string
  id: string | number
  objectCode: string
  bizId: string | number
  bizNo?: string
  bizDescription?: string
  projectId: string | number
  actionType: string
  actionName: string
  reason?: string
  operatorUserId: string | number
  operatorUserName?: string
  operatorDeptId?: string | number
  operatorDeptName?: string
  operateTime: string | number | number[] | null
  remark?: string
}

export interface ProjectOperationLogPageResult {
  list: ProjectOperationLogVO[]
  total: number
}

export const ProjectOperationLogApi = {
  getPage: async (params: ProjectOperationLogPageReqVO) => {
    return await request.get<ProjectOperationLogPageResult>({
      url: '/project/operation-log/page',
      params
    })
  },
  getProjectPage: async (params: ProjectOperationLogProjectPageReqVO) => {
    return await request.get<ProjectOperationLogPageResult>({
      url: '/project/operation-log/project-page',
      params
    })
  },
  getContractPage: async (params: ProjectOperationLogContractPageReqVO) => {
    return await request.get<ProjectOperationLogPageResult>({
      url: '/project/operation-log/contract-page',
      params
    })
  }
}
