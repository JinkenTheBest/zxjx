import { normalizeLongId } from '@/domain/longId'
import { request } from '@/platform/request'

export interface PageResult<T> { list: T[]; total: number }
type RawPage<T> = { list?: T[]; records?: T[]; total?: number }
const id = (value: unknown, node: string): string => {
  const result = normalizeLongId(value)
  if (!result) throw new Error(`${node}：服务返回了无效编号`)
  return result
}
const page = <T, R>(value: RawPage<T>, map: (item: T) => R): PageResult<R> => ({ list: (value.list || value.records || []).map(map), total: Number(value.total || 0) })

export interface Project {
  id: string; projectCode: string; projectName: string; projectType?: 'REPAIR' | 'PROCESS'; customerId?: string; customerName?: string
  productName?: string; specModel?: string; productQty: string; productUnit?: string; status: string
  contractAmount?: string; totalCostAmount?: string; profitAmount?: string; profitRate?: string | null
  taxRate?: string | null; netAmount?: string | null; effectiveContractAmount?: string | null
  contractAmountText?: string | null
  acceptedQualifiedQty?: string; acceptanceProgressPercent?: string; ownerUserName?: string; ownerDeptName?: string
  startDate?: unknown; returnToFactoryDate?: unknown; planFinishDate?: unknown; finishDate?: unknown; customData?: Record<string, unknown>; remark?: string
}
type RawProject = Omit<Project, 'id' | 'customerId'> & { id: unknown; customerId?: unknown }
const project = (value: RawProject): Project => ({ ...value, id: id(value.id, '项目读取'), customerId: value.customerId == null ? undefined : id(value.customerId, '项目客户读取') })
export interface ProjectSave { id?: string; projectName: string; projectType: 'REPAIR' | 'PROCESS'; customerId: string; productName?: string; specModel?: string; productQty: string; productUnit?: string; status: 'opened'; contractAmount?: string; taxRate?: string; startDate?: string; returnToFactoryDate?: string | null; planFinishDate?: string; customData?: Record<string, unknown>; remark?: string }
export type ProjectUpdate = Omit<ProjectSave, 'id' | 'projectType' | 'productQty'>
  & Partial<Pick<ProjectSave, 'projectType' | 'productQty'>> & { id: string }
export interface SimpleOption { id: string; name: string }
export const getProjectPage = async (query: Record<string, string | number | undefined>) => page(await request<RawPage<RawProject>>({ url: '/project/base/page', query, businessNode: '项目列表读取' }), project)
export const getProject = async (projectId: string) => project(await request<RawProject>({ url: '/project/base/get', query: { id: projectId }, businessNode: '项目详情读取' }))
export const createProject = (data: ProjectSave) => request<string>({ url: '/project/base/create', method: 'POST', data, businessNode: '项目创建', preventDuplicate: true })
export const updateProject = (data: ProjectUpdate) => request<boolean>({ url: '/project/base/update', method: 'PUT', data, businessNode: '项目更新', preventDuplicate: true })
export const getProjectOptions = async (projectType?: 'PROCESS' | 'REPAIR') => {
  const result = await request<RawPage<{ id: unknown; projectCode: string; projectName: string; projectType?: 'PROCESS' | 'REPAIR' }>>({ url: '/project/mobile/project-option/page', query: { pageNo: 1, pageSize: 100, projectType }, businessNode: '项目选项读取' })
  return (result.list || result.records || []).map((item) => ({ id: id(item.id, '项目选项读取'), name: item.projectName.trim() || '项目名称不可用', projectType: item.projectType }))
}
export const getCustomers = async () => (await request<Array<{ id: unknown; customerName: string }>>({ url: '/project/customer/simple-list', businessNode: '客户选项读取' })).map((item) => ({ id: id(item.id, '客户选项读取'), name: item.customerName }))
export const getUsers = async () => (await request<Array<{ id: unknown; deptId?: unknown; nickname?: string; username?: string }>>({ url: '/system/user/simple-list', businessNode: '人员选项读取' })).map((item) => ({ id: id(item.id, '人员选项读取'), deptId: item.deptId == null ? '' : id(item.deptId, '人员部门读取'), name: item.nickname || item.username || '名称不可用' }))
export const getDepts = async () => (await request<Array<{ id: unknown; name?: string }>>({ url: '/system/dept/simple-list', businessNode: '部门选项读取' })).map((item) => ({ id: id(item.id, '部门选项读取'), name: item.name || '名称不可用' }))

export interface DrawingFile { url: string; name: string }
export interface TechnicalPrepare { id: string; prepareNo: string; projectId: string; projectCode?: string; projectName?: string; projectType?: 'REPAIR' | 'PROCESS'; customerName?: string; productQty?: string; technicalOwnerUserId?: string; technicalOwnerUserName?: string; status: string; drawingFiles?: DrawingFile[]; drawingUrl?: string; drawingDescription?: string; processRequirement?: string; technicalRequirement?: string; safetyRequirement?: string; customData?: Record<string, unknown>; remark?: string }
type RawTechnical = Omit<TechnicalPrepare, 'id' | 'projectId' | 'technicalOwnerUserId'> & { id: unknown; projectId: unknown; technicalOwnerUserId?: unknown }
const technical = (value: RawTechnical): TechnicalPrepare => ({ ...value, id: id(value.id, '技术准备读取'), projectId: id(value.projectId, '技术准备项目读取'), technicalOwnerUserId: value.technicalOwnerUserId == null ? undefined : id(value.technicalOwnerUserId, '技术负责人读取'), drawingFiles: value.drawingFiles || (value.drawingUrl ? [{ url: value.drawingUrl, name: decodeURIComponent(value.drawingUrl.split(/[?#]/)[0].split('/').pop() || '图纸文件') }] : []) })
export type TechnicalSave = Omit<TechnicalPrepare, 'id' | 'status'> & { id?: string }
export const getTechnicalPage = async (query: Record<string, string | number | undefined>) => page(await request<RawPage<RawTechnical>>({ url: '/project/technical-prepare/page', query, businessNode: '技术准备列表读取' }), technical)
export const getTechnical = async (technicalId: string) => technical(await request<RawTechnical>({ url: '/project/technical-prepare/get', query: { id: technicalId }, businessNode: '技术准备详情读取' }))
export const createTechnical = (data: TechnicalSave) => request<string>({ url: '/project/technical-prepare/create', method: 'POST', data, businessNode: '技术准备创建', preventDuplicate: true })
export const updateTechnical = (data: TechnicalSave & { id: string }) => request<boolean>({ url: '/project/technical-prepare/update', method: 'PUT', data, businessNode: '技术准备更新', preventDuplicate: true })

export interface TemplateItem { id?: string; processCode: string; processName: string; sortNo: number; weightPercent: string; initialLaborAmount?: string; taxRate?: string | null; netInitialLaborAmount?: string | null; targetQty?: string; planStartDate?: string; planFinishDate?: string; defaultOwnerDeptId?: string; defaultOwnerUserId?: string; remark?: string }
export interface ProcessTemplate { id: string; templateCode: string; templateName: string; enabled: boolean; remark?: string; itemCount?: number; items?: TemplateItem[] }
type RawTemplate = Omit<ProcessTemplate, 'id'> & { id: unknown }
const template = (value: RawTemplate): ProcessTemplate => ({ ...value, id: id(value.id, '工序模板读取'), items: value.items?.map((item) => ({ ...item, id: item.id == null ? undefined : String(item.id), defaultOwnerDeptId: item.defaultOwnerDeptId == null ? undefined : String(item.defaultOwnerDeptId), defaultOwnerUserId: item.defaultOwnerUserId == null ? undefined : String(item.defaultOwnerUserId) })) })
export type TemplateSave = Omit<ProcessTemplate, 'id' | 'itemCount'> & { id?: string; items: TemplateItem[] }
export const getTemplatePage = async (query: Record<string, string | number | boolean | undefined>) => page(await request<RawPage<RawTemplate>>({ url: '/project/process-template/page', query, businessNode: '工序模板列表读取' }), template)
export const getTemplate = async (templateId: string) => template(await request<RawTemplate>({ url: '/project/process-template/get', query: { id: templateId }, businessNode: '工序模板详情读取' }))
export const createTemplate = (data: TemplateSave) => request<string>({ url: '/project/process-template/create', method: 'POST', data, businessNode: '工序模板创建', preventDuplicate: true })
export const updateTemplate = (data: TemplateSave & { id: string }) => request<boolean>({ url: '/project/process-template/update', method: 'PUT', data, businessNode: '工序模板更新', preventDuplicate: true })
export const deleteTemplate = (templateId: string, reason: string) => request<boolean>({ url: '/project/process-template/delete', method: 'DELETE', query: { id: templateId, reason }, businessNode: '工序模板删除', preventDuplicate: true })
export const getTemplateOptions = async () => (await getTemplatePage({ pageNo: 1, pageSize: 100, enabled: true })).list.map((item) => ({ id: item.id, name: `${item.templateCode} · ${item.templateName}` }))

export interface ProcessTask { additionalLaborAmount?: string; totalLaborAmount?: string; id: string; projectId: string; projectName?: string; projectType?: 'REPAIR' | 'PROCESS'; templateId?: string; templateName?: string; processCode: string; processName: string; sortNo?: number; weightPercent?: string | number; initialLaborAmount?: string; taxRate?: string | null; netInitialLaborAmount?: string | null; targetQty?: string; ownerDeptId?: string; ownerDeptName?: string; ownerUserId?: string; ownerUserName?: string; status: string; progressPercent?: string | number; startTime?: unknown; finishTime?: unknown; planStartDate?: unknown; planFinishDate?: unknown; overdue?: boolean | null; overdueDays?: number | null; customData?: Record<string, unknown>; remark?: string }
type RawTask = Omit<ProcessTask, 'id' | 'projectId'> & { id: unknown; projectId: unknown }
const task = (value: RawTask): ProcessTask => ({ ...value, id: id(value.id, '工序任务读取'), projectId: id(value.projectId, '工序项目读取'), templateId: value.templateId == null ? undefined : String(value.templateId), ownerDeptId: value.ownerDeptId == null ? undefined : String(value.ownerDeptId), ownerUserId: value.ownerUserId == null ? undefined : String(value.ownerUserId) })
export const getTaskPage = async (query: Record<string, string | number | undefined>) => page(await request<RawPage<RawTask>>({ url: '/project/process-task/page', query, businessNode: '工序任务列表读取' }), task)
export const getTask = async (taskId: string) => task(await request<RawTask>({ url: '/project/process-task/get', query: { id: taskId }, businessNode: '工序任务详情读取' }))
export const generateTasks = (projectId: string, templateId: string) => request<boolean>({ url: '/project/process-task/generate-from-template', method: 'POST', query: { projectId, templateId }, businessNode: '工序生成', preventDuplicate: true })
export interface Assignment { additionalLaborAmount?: string; taxRate?: string; feeDate?: string; requestId?: string; id: string; ownerDeptId: string; ownerUserId: string; reason?: string }
export const assignTask = (query: Assignment) => request<boolean>({ url: '/project/process-task/assign', method: 'POST', query: { ...query }, businessNode: '工序派工', preventDuplicate: true })
export const withdrawTask = (idValue: string, reason: string) => request<boolean>({ url: '/project/process-task/withdraw', method: 'POST', query: { id: idValue, reason }, businessNode: '工序撤回派工', preventDuplicate: true })

export interface DispatchHistory {
  additionalLaborAmount?: string
  grossAdditionalLaborAmount?: string | null
  taxRate?: string | null
  netAdditionalLaborAmount?: string | null
  feeDate?: unknown; occurDate?: unknown; laborMonth?: string; totalLaborAmount?: string; id: string; projectId: string; projectName?: string; processTaskId: string; processName?: string; actionType: string; fromOwnerDeptName?: string; fromOwnerUserName?: string; toOwnerDeptName?: string; toOwnerUserName?: string; transferProgress?: string; reason?: string; operatorUserName?: string; operateTime?: unknown; beforeSnapshot?: Record<string, unknown>; afterSnapshot?: Record<string, unknown>; remark?: string
}
type RawHistory = Omit<DispatchHistory, 'id' | 'projectId' | 'processTaskId'> & { id: unknown; projectId: unknown; processTaskId: unknown }
const history = (value: RawHistory): DispatchHistory => ({ ...value, id: id(value.id, '调度记录读取'), projectId: id(value.projectId, '调度项目读取'), processTaskId: id(value.processTaskId, '调度工序读取') })
export const getHistoryPage = async (query: Record<string, string | number | undefined>) => page(await request<RawPage<RawHistory>>({ url: '/project/dispatch-history/page', query, businessNode: '调度记录列表读取' }), history)
export const getHistory = async (historyId: string) => history(await request<RawHistory>({ url: '/project/dispatch-history/get', query: { id: historyId }, businessNode: '调度记录详情读取' }))

export interface RepairLaborSummary { totalAmount: string; locked: boolean; lockReason?: string }
export interface RepairLaborRow { id: string; projectId?: string; ownerDeptId?: string; ownerDeptName?: string; ownerUserId?: string; ownerUserName?: string; amount: string; taxRate?: string | null; netAmount?: string | null; feeDate: unknown; operatorUserId?: string; operatorName?: string; createTime?: unknown }
export const getRepairLaborSummary = (projectId: string) => request<RepairLaborSummary>({ url: '/project/repair-labor/summary', query: { projectId }, businessNode: '维修普通工费汇总读取' })
export const getRepairLaborPage = async (projectId: string, pageNo = 1, pageSize = 100) => page(await request<RawPage<Omit<RepairLaborRow, 'id'> & { id: unknown }>>({ url: '/project/repair-labor/page', query: { projectId, pageNo, pageSize }, businessNode: '维修普通工费记录读取' }), (item) => ({ ...item, id: id(item.id, '维修普通工费记录读取') }))
export const createRepairLabor = async (data: { projectId: string; ownerDeptId: string; ownerUserId: string; amount: string; taxRate: string; feeDate: string; requestId: string }) => id(await request<unknown>({ url: '/project/repair-labor/create', method: 'POST', data, businessNode: '维修普通工费新增', preventDuplicate: true }), '维修普通工费新增')
