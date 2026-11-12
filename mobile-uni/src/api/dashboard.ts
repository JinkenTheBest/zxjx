import { request } from '@/platform/request'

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

export const getDashboardSummary = () => request<DashboardSummary>({
  url: '/project/dashboard/summary',
  businessNode: '经营驾驶舱摘要'
})

export interface DashboardProject {
  projectId: string
  projectCode: string
  projectName: string
  status: string
  progressPercent: DashboardNumber
  planFinishDate?: string | number[]
}
export interface DashboardProjectStatus {
  totalProjectCount: DashboardNumber
  statusDistributionList: { status: string; count: DashboardNumber }[]
}
export interface DashboardProjectRank { rankList: DashboardProject[] }
export interface DashboardReceiptTrend {
  totalReceiptAmount: DashboardNumber
  totalReceiptCount: DashboardNumber
  trendList: { receiptDate: string | number[]; receiptAmount: DashboardNumber; receiptCount: DashboardNumber }[]
}
export interface DashboardWarning {
  materialId: string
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
export interface DashboardWarningList {
  totalWarningCount: DashboardNumber
  highWarningCount: DashboardNumber
  mediumWarningCount: DashboardNumber
  lowWarningCount: DashboardNumber
  warningDistributionList?: { warningLevel: string; count: DashboardNumber }[]
  warningList: DashboardWarning[]
}
export interface DashboardOverdue {
  overdueCount: DashboardNumber
  overdueProjectList: (DashboardProject & { overdueDays: DashboardNumber })[]
}
export interface DashboardCostItem {
  structureType: string
  amount: DashboardNumber
  ledgerCount: DashboardNumber
  workHours?: DashboardNumber
}
export interface DashboardCostStructure {
  totalCostAmount: DashboardNumber
  ledgerCount: DashboardNumber
  costTypeStructureList: DashboardCostItem[]
  sourceTypeStructureList?: DashboardCostItem[]
}

export const getDashboardProjectStatus = () => request<DashboardProjectStatus>({ url: '/project/dashboard/project-status', businessNode: '经营驾驶舱项目分布' })
export const getDashboardProjectRank = () => request<DashboardProjectRank>({ url: '/project/dashboard/project-rank', businessNode: '经营驾驶舱项目进度' })
export const getDashboardReceiptTrend = () => request<DashboardReceiptTrend>({ url: '/project/dashboard/receipt-trend', businessNode: '经营驾驶舱回款趋势' })
export const getDashboardWarningList = () => request<DashboardWarningList>({ url: '/project/dashboard/warning-list', businessNode: '经营驾驶舱物料预警' })
export const getDashboardOverdueProjects = () => request<DashboardOverdue>({ url: '/project/dashboard/overdue-projects', businessNode: '经营驾驶舱延期项目' })
export const getDashboardCostStructure = () => request<DashboardCostStructure>({ url: '/project/dashboard/cost-structure', businessNode: '经营驾驶舱成本构成' })
