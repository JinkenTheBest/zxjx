import request from '@/config/axios'

export interface DashboardSummary {
  projectCount: number
  inProgressProjectCount: number
  finishedProjectCount: number
  overdueProjectCount: number
  processTaskCount: number
  inProgressProcessTaskCount: number
  todoApprovalCount: number
  todayWorkReportCount: number
  totalContractAmount: string | number
  totalCostAmount: string | number
  totalProfitAmount: string | number
  averageProfitRate: number | string | null
  averageProgressPercent: number
}

export interface ProjectRankItem {
  projectId: number
  projectCode: string
  projectName: string
  status: string
  progressPercent: number
  planFinishDate?: string
}

export interface ProjectRankResult {
  rankList: ProjectRankItem[]
}

export interface ProjectStatusResult {
  totalProjectCount: number
  statusDistributionList: Array<{ status: string; count: number }>
}

export interface WarningItem {
  materialId: number
  materialCode: string
  materialName: string
  specModel?: string
  unit?: string
  warningLevel: string
  warningReason: string
  safeStock: number
  currentStock: number
  availableStock: number
  stockGap: number
}

export interface WarningResult {
  totalWarningCount: number
  highWarningCount: number
  mediumWarningCount: number
  lowWarningCount: number
  warningList: WarningItem[]
}

export interface OverdueItem extends ProjectRankItem {
  overdueDays: number
}

export interface OverdueResult {
  overdueCount: number
  overdueProjectList: OverdueItem[]
}

export interface CostStructureResult {
  totalCostAmount: string | number
  ledgerCount: number
  costTypeStructureList: Array<{ structureType: string; amount: string | number; ledgerCount: number }>
}

const get = <T>(path: string) => request.get<T>({ url: `/project/dashboard/${path}` })

export const ProjectDashboardApi = {
  getSummary: () => get<DashboardSummary>('summary'),
  getProjectStatus: () => get<ProjectStatusResult>('project-status'),
  getProjectRank: () => get<ProjectRankResult>('project-rank'),
  getWarningList: () => get<WarningResult>('warning-list'),
  getOverdueProjects: () => get<OverdueResult>('overdue-projects'),
  getCostStructure: () => get<CostStructureResult>('cost-structure')
}
