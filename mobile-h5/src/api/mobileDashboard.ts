import { request } from '@/utils/request'
import type { LongId } from '@/api/mobileReport'

export type DashboardNumber = number | string | null | undefined

export interface DashboardSummary {
  projectCount: DashboardNumber
  inProgressProjectCount: DashboardNumber
  finishedProjectCount: DashboardNumber
  overdueProjectCount: DashboardNumber
  processTaskCount: DashboardNumber
  inProgressProcessTaskCount: DashboardNumber
  todoApprovalCount: DashboardNumber
  todayWorkReportCount: DashboardNumber
  totalContractAmount: DashboardNumber
  totalReceivedAmount: DashboardNumber
  unreceivedAmount: DashboardNumber
  totalCostAmount: DashboardNumber
  totalProfitAmount: DashboardNumber
  averageProfitRate: DashboardNumber
  averageProgressPercent: DashboardNumber
}

export interface DashboardProjectItem {
  projectId: LongId
  projectCode: string
  projectName: string
  status: string
  progressPercent: DashboardNumber
  planFinishDate?: string
}

export interface ProjectStatusResult {
  totalProjectCount: DashboardNumber
  statusDistributionList?: Array<{ status: string; count: DashboardNumber }>
}

export interface ProjectRankResult {
  rankList?: DashboardProjectItem[]
}

export interface ReceiptTrendResult {
  totalReceiptAmount: DashboardNumber
  totalReceiptCount: DashboardNumber
  trendList?: Array<{
    receiptDate: string
    receiptAmount: DashboardNumber
    receiptCount: DashboardNumber
  }>
}

export interface WarningItem {
  materialId: LongId
  materialCode: string
  materialName: string
  specModel?: string
  unit?: string
  warningLevel: string
  warningReason: string
  safeStock: DashboardNumber
  currentStock: DashboardNumber
  availableStock: DashboardNumber
  stockGap: DashboardNumber
}

export interface WarningResult {
  totalWarningCount: DashboardNumber
  highWarningCount: DashboardNumber
  mediumWarningCount: DashboardNumber
  lowWarningCount: DashboardNumber
  warningList?: WarningItem[]
}

export interface OverdueResult {
  overdueCount: DashboardNumber
  overdueProjectList?: Array<DashboardProjectItem & { overdueDays: DashboardNumber }>
}

export interface CostStructureResult {
  totalCostAmount: DashboardNumber
  ledgerCount: DashboardNumber
  costTypeStructureList?: Array<{
    structureType: string
    amount: DashboardNumber
    ledgerCount: DashboardNumber
  }>
}

const getDashboard = <T>(path: string) => request.get<T>({ url: `/project/dashboard/${path}` })

export const getDashboardSummary = () => getDashboard<DashboardSummary>('summary')
export const getDashboardProjectStatus = () => getDashboard<ProjectStatusResult>('project-status')
export const getDashboardProjectRank = () => getDashboard<ProjectRankResult>('project-rank')
export const getDashboardReceiptTrend = () => getDashboard<ReceiptTrendResult>('receipt-trend')
export const getDashboardWarningList = () => getDashboard<WarningResult>('warning-list')
export const getDashboardOverdueProjects = () => getDashboard<OverdueResult>('overdue-projects')
export const getDashboardCostStructure = () => getDashboard<CostStructureResult>('cost-structure')
