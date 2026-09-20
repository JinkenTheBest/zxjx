import type {
  ProjectOperationLogPageReqVO,
  ProjectOperationLogPageResult,
  ProjectOperationLogProjectPageReqVO,
  ProjectOperationLogContractPageReqVO,
  ProjectOperationLogVO
} from '@/api/project/operationLog'

export interface OperationLogPanelState {
  pageNo: number
  pageSize: number
  total: number
  logs: ProjectOperationLogVO[]
  loading: boolean
  errorMessage: string
}

export function createOperationLogPanelState(): OperationLogPanelState

export function createOperationLogPanelController(options: {
  state: OperationLogPanelState
  getPage: (params: ProjectOperationLogPageReqVO) => Promise<ProjectOperationLogPageResult>
  getProjectPage: (params: ProjectOperationLogProjectPageReqVO) => Promise<ProjectOperationLogPageResult>
  getContractPage: (params: ProjectOperationLogContractPageReqVO) => Promise<ProjectOperationLogPageResult>
}): {
  load: (context:
    | ({ type?: 'object' } & Omit<ProjectOperationLogPageReqVO, 'pageNo' | 'pageSize'>)
    | ({ type: 'project' } & Omit<ProjectOperationLogProjectPageReqVO, 'pageNo' | 'pageSize'>)
    | ({ type: 'contract' } & Omit<ProjectOperationLogContractPageReqVO, 'pageNo' | 'pageSize'>)
  ) => Promise<boolean>
}
