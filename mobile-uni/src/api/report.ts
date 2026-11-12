import { request } from '@/platform/request'

export interface ReportDefinition { id: string; reportCode: string; reportName: string; defaultFlag?: boolean; sortConfig?: { field?: string; order?: string }; filterConfig?: Record<string, unknown>; pageSize?: number }
export interface ReportFilter { fieldCode: string; operator: string; value?: unknown }
export interface ReportSort { fieldCode: string; order: 'asc' | 'desc' }
export interface ReportQuery { reportCode: string; projectId?: string; filters?: ReportFilter[]; groupBy?: string[]; sorts?: ReportSort[]; asOfDate?: string }
export interface ReportColumn { fieldCode: string; title: string; width?: number; align?: 'left' | 'center' | 'right'; fixed?: 'left' | 'right'; sortable?: boolean; summary?: boolean }
export interface ReportSection { sectionCode: string; title: string; columns: ReportColumn[]; rows: Record<string, unknown>[]; total: number; totalUnit: string }
export interface ReportResult { reportCode: string; reportName: string; description?: string; totalLabel?: string; columns: ReportColumn[]; rows: Record<string, unknown>[]; total: number; summaryCards?: { title: string; value: unknown; unit?: string }[]; sections?: ReportSection[] }

export const getReportDefinitions = (pageNo = 1) => request<{ list: ReportDefinition[]; total: number }>({ url: '/project/report/def/page', query: { pageNo, pageSize: 100 }, businessNode: '报表目录读取' })
export const queryProjectReport = (data: ReportQuery) => request<ReportResult>({ url: '/project/report/query', method: 'POST', data, businessNode: '报表查询' })
