import request from '@/config/axios'
import { normalizeWarehouseId } from '@/api/project/warehouse'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'

export type ProjectApplicationAction = 'EDIT' | 'SUBMIT' | 'DELETE' | 'WITHDRAW' | 'CHANGE'
export type ProjectMaterialRequisitionOwnerType = 'PROJECT' | 'COMPANY'

export interface ProjectMaterialRequisitionPageReqVO extends PageParam {
  requisitionNo?: string
  projectId?: string
  applicantUserId?: string
  applicantDeptId?: string
  approvalStatus?: string
  aiRiskLevel?: string
}

export interface ProjectMaterialRequisitionItemSaveReqVO {
  id?: string
  materialId: string
  warehouseId: string
  qty: string
  remark?: string
}

export interface ProjectMaterialRequisitionSaveReqVO {
  id?: string
  requisitionNo: string
  ownerType: ProjectMaterialRequisitionOwnerType
  projectId?: string
  applicantUserId: string
  applicantDeptId?: string
  reason?: string
  aiRiskLevel?: string
  customData?: Record<string, unknown>
  items: ProjectMaterialRequisitionItemSaveReqVO[]
}

export interface ProjectMaterialRequisitionSubmitReqVO {
  id: string
  startUserSelectAssignees?: Record<string, string[]>
}

export interface ProjectMaterialRequisitionUpdateReqVO
  extends ProjectMaterialRequisitionSaveReqVO {
  id: string
}

export interface ProjectMaterialRequisitionItemVO
  extends ProjectMaterialRequisitionItemSaveReqVO {
  id: string
  materialName?: string
  warehouseCode?: string
  warehouseName?: string
  requisitionId: string
  readonly unitPrice?: string
  readonly amount?: string
}

export interface ProjectMaterialRequisitionOutboundSummary {
  resultStatus: 'NOT_POSTED' | 'POSTED' | 'LEGACY_NO_FIFO'
  outboundTime: string | null
  costDate: string | null
  originalBookingAmount: string | null
  effectiveAmount: string | null
}

export interface ProjectMaterialRequisitionPriceRevision {
  revisionId: string
  version: number
  costAdjustmentId: string
  beforeUnitPrice: string
  afterUnitPrice: string
  beforeGrossUnitPrice?: string | null
  beforeTaxRate?: string | null
  beforeNetUnitPrice?: string | null
  afterGrossUnitPrice?: string | null
  afterTaxRate?: string | null
  afterNetUnitPrice?: string | null
  reason: string | null
  operatorUserId: string | null
  operatorName: string | null
  operateTime: string
}
export interface ProjectMaterialRequisitionOutboundAllocation {
  batchId: string
  stockLedgerId: string
  qty: string
  consumedUnitPrice: string
  consumedAmount: string
  taxRate?: string | null
  netUnitPrice?: string | null
  netAmount?: string | null
  consumedPriceVersion: number
  effectiveUnitPrice: string
  effectiveAmount: string
  effectivePriceVersion: number
  inboundTime: string
  sourceType: string
  sourceDocumentNo: string | null
  priceRevisions: ProjectMaterialRequisitionPriceRevision[]
}

export interface ProjectMaterialRequisitionOutboundItem {
  requisitionItemId: string
  materialId: string
  materialCode: string
  materialName: string
  specModel: string | null
  unit: string
  qty: string
  allocations: ProjectMaterialRequisitionOutboundAllocation[]
}

export interface ProjectMaterialRequisitionOutboundWarehouse {
  warehouseId: string
  warehouseCode: string
  warehouseName: string
  originalAmount: string
  effectiveAmount: string
  items: ProjectMaterialRequisitionOutboundItem[]
}

export interface ProjectMaterialRequisitionOutboundVO {
  requisitionId: string
  requisitionNo: string
  ownerType: ProjectMaterialRequisitionOwnerType
  projectId: string | null
  projectName: string | null
  summary: ProjectMaterialRequisitionOutboundSummary
  warehouses: ProjectMaterialRequisitionOutboundWarehouse[]
}

export interface ProjectMaterialRequisitionOutboundPageReqVO extends PageParam {
  warehouseId: string
  requisitionNo?: string
}

export interface ProjectMaterialRequisitionVO
  extends Omit<ProjectMaterialRequisitionSaveReqVO, 'items' | 'projectId'> {
  availableActions?: ProjectApplicationAction[]
  projectId?: string | null
  projectName?: string | null
  applicantUserName?: string
  applicantDeptName?: string
  readonly planApprovalId?: string
  readonly planApprovalNo?: string
  itemCount?: number
  id: string
  rootApplyId?: string
  parentApplyId?: string
  versionNo?: number
  latestFlag?: boolean
  processInstanceId?: string
  approvalStatus: string
  items?: ProjectMaterialRequisitionItemVO[]
  outboundSummary: ProjectMaterialRequisitionOutboundSummary
  createTime: string
}

const requireOutbound = (condition: boolean, reason = '返回数据格式异常'): void => {
  if (!condition) throw new Error(`领料出库查询失败：${reason}`)
}
const validId = (value: unknown): value is string =>
  typeof value === 'string' && !!normalizeWarehouseId(value)
const record = (value: unknown): Record<string, unknown> => {
  requireOutbound(!!value && typeof value === 'object' && !Array.isArray(value))
  return value as Record<string, unknown>
}
const requiredText = (value: unknown): boolean => typeof value === 'string' && !!value.trim()
const nullableText = (value: unknown): boolean => value === null || typeof value === 'string'
const validDate = (value: unknown): boolean => typeof value === 'string'
  && /^\d{4}-\d{2}-\d{2}$/.test(value) && formatDisplayDate(value, '') === value
const validTime = (value: unknown): boolean => typeof value === 'string'
  && /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d{1,9})?$/.test(value)
  && formatDisplayDateTime(value, '') === value.slice(0, 19).replace('T', ' ')
const validDecimal = (value: unknown, integers: number, scale: number): value is string => {
  if (typeof value !== 'string' || !/^\d+(?:\.\d+)?$/.test(value)) return false
  const [whole, fraction = ''] = value.split('.')
  return whole.replace(/^0+(?=\d)/, '').length <= integers && fraction.length <= scale
}
const validQuantity = (value: unknown): boolean => validDecimal(value, 14, 4) && /[1-9]/.test(value)
const validVersion = (value: unknown): boolean => Number.isSafeInteger(value) && (value as number) >= 0
const validateSummary = (input: unknown): ProjectMaterialRequisitionOutboundSummary => {
  const value = record(input)
  requireOutbound(['NOT_POSTED', 'POSTED', 'LEGACY_NO_FIFO'].includes(value.resultStatus as string))
  if (value.resultStatus === 'POSTED') {
    requireOutbound(validTime(value.outboundTime) && validDate(value.costDate))
    requireOutbound(validDecimal(value.originalBookingAmount, 30, 12) && validDecimal(value.effectiveAmount, 30, 12))
  } else {
    requireOutbound(['outboundTime', 'costDate', 'originalBookingAmount', 'effectiveAmount'].every(key => value[key] === null))
  }
  return value as unknown as ProjectMaterialRequisitionOutboundSummary
}
const validateOutbound = (input: unknown, id?: string, warehouseId?: string): ProjectMaterialRequisitionOutboundVO => {
  const value = record(input)
  requireOutbound(validId(value.requisitionId) && requiredText(value.requisitionNo))
  requireOutbound(value.ownerType === 'PROJECT' || value.ownerType === 'COMPANY')
  requireOutbound(value.ownerType === 'PROJECT'
    ? validId(value.projectId) && nullableText(value.projectName)
    : value.projectId === null && value.projectName === null)
  requireOutbound(!id || value.requisitionId === id, '返回领料范围不一致')
  const summary = validateSummary(value.summary)
  requireOutbound(Array.isArray(value.warehouses))
  const warehouses = value.warehouses as unknown[]
  requireOutbound(summary.resultStatus === 'POSTED' ? warehouses.length > 0 : warehouses.length === 0)
  if (warehouseId && summary.resultStatus === 'POSTED') requireOutbound(warehouses.length === 1, '返回领料范围不一致')
  const warehouseIds = new Set<string>(), itemIds = new Set<string>()
  for (const input of warehouses) {
    const warehouse = record(input)
    requireOutbound(validId(warehouse.warehouseId) && !warehouseIds.has(warehouse.warehouseId as string))
    warehouseIds.add(warehouse.warehouseId as string)
    requireOutbound(!warehouseId || warehouse.warehouseId === warehouseId, '返回领料范围不一致')
    requireOutbound(requiredText(warehouse.warehouseCode) && requiredText(warehouse.warehouseName))
    requireOutbound(validDecimal(warehouse.originalAmount, 30, 12) && validDecimal(warehouse.effectiveAmount, 30, 12))
    requireOutbound(Array.isArray(warehouse.items) && warehouse.items.length > 0)
    for (const input of warehouse.items as unknown[]) {
      const item = record(input)
      requireOutbound(validId(item.requisitionItemId) && validId(item.materialId) && !itemIds.has(item.requisitionItemId as string))
      itemIds.add(item.requisitionItemId as string)
      requireOutbound(requiredText(item.materialCode) && requiredText(item.materialName)
        && typeof item.unit === 'string' && nullableText(item.specModel))
      requireOutbound(validQuantity(item.qty) && Array.isArray(item.allocations) && item.allocations.length > 0)
      const batchIds = new Set<string>()
      for (const input of item.allocations as unknown[]) {
        const allocation = record(input)
        requireOutbound(validId(allocation.batchId) && validId(allocation.stockLedgerId) && !batchIds.has(allocation.batchId as string))
        batchIds.add(allocation.batchId as string)
        requireOutbound(validQuantity(allocation.qty) && validTime(allocation.inboundTime) && requiredText(allocation.sourceType))
        requireOutbound(['consumedUnitPrice', 'effectiveUnitPrice'].every(key => validDecimal(allocation[key], 16, 8)))
        requireOutbound(['consumedAmount', 'effectiveAmount'].every(key => validDecimal(allocation[key], 30, 12)))
        requireOutbound(validVersion(allocation.consumedPriceVersion) && validVersion(allocation.effectivePriceVersion))
        requireOutbound(allocation.sourceType === 'stock_initialization'
          ? allocation.sourceDocumentNo === null : requiredText(allocation.sourceDocumentNo))
        requireOutbound(Array.isArray(allocation.priceRevisions))
        for (const input of allocation.priceRevisions as unknown[]) {
          const revision = record(input)
          requireOutbound(validId(revision.revisionId) && validId(revision.costAdjustmentId) && validVersion(revision.version))
          requireOutbound(['beforeUnitPrice', 'afterUnitPrice'].every(key => validDecimal(revision[key], 16, 8)))
          requireOutbound(nullableText(revision.reason) && nullableText(revision.operatorName))
          requireOutbound(revision.operatorUserId === null || validId(revision.operatorUserId))
          requireOutbound(typeof revision.operateTime === 'string'
            && /^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$/.test(revision.operateTime)
            && formatDisplayDateTime(revision.operateTime, '') === revision.operateTime)
        }
      }
    }
  }
  return value as unknown as ProjectMaterialRequisitionOutboundVO
}

// 原接口可返回安全小整数ID；新出库DTO只接受字符串，不把已丢精度的数字转成字符串。
const readRequisition = (input: ProjectMaterialRequisitionVO): ProjectMaterialRequisitionVO => {
  const value = { ...record(input) }
  requireOutbound(value.ownerType === 'PROJECT' || value.ownerType === 'COMPANY')
  requireOutbound(!!normalizeWarehouseId(value.id))
  for (const key of ['id', 'projectId', 'applicantUserId', 'applicantDeptId', 'planApprovalId', 'rootApplyId', 'parentApplyId']) {
    if (value[key] == null) continue
    const id = normalizeWarehouseId(value[key])
    requireOutbound(!!id)
    value[key] = id
  }
  value.outboundSummary = validateSummary(value.outboundSummary)
  if (value.items != null) {
    requireOutbound(Array.isArray(value.items))
    value.items = (value.items as unknown[]).map(input => {
      const item = { ...record(input) }
      for (const key of ['id', 'requisitionId', 'materialId', 'warehouseId']) {
        if (item[key] == null) continue
        const id = normalizeWarehouseId(item[key])
        requireOutbound(!!id)
        item[key] = id
      }
      return item
    })
  }
  return value as unknown as ProjectMaterialRequisitionVO
}

const savePayload = (data: ProjectMaterialRequisitionSaveReqVO): ProjectMaterialRequisitionSaveReqVO => {
  if (!data || !['PROJECT', 'COMPANY'].includes(data.ownerType)) throw new Error('领料申请保存失败：请选择项目或公司归属')
  if (data.ownerType === 'PROJECT' && !validId(data.projectId)) throw new Error('领料申请保存失败：请选择有效项目')
  if (!requiredText(data.requisitionNo) || !validId(data.applicantUserId)
    || (data.id !== undefined && !validId(data.id))) throw new Error('领料申请保存失败：申请主体信息不完整')
  if (data.applicantDeptId && !validId(data.applicantDeptId)) throw new Error('领料申请保存失败：申请部门信息无效')
  if (!Array.isArray(data.items) || !data.items.length) throw new Error('领料申请保存失败：至少需要一条领料明细')
  return {
    ...(data.id !== undefined ? { id: data.id } : {}),
    requisitionNo: data.requisitionNo,
    ownerType: data.ownerType,
    ...(data.ownerType === 'PROJECT' ? { projectId: data.projectId } : {}),
    applicantUserId: data.applicantUserId,
    ...(data.applicantDeptId ? { applicantDeptId: data.applicantDeptId } : {}),
    ...(data.reason !== undefined ? { reason: data.reason } : {}),
    ...(data.aiRiskLevel !== undefined ? { aiRiskLevel: data.aiRiskLevel } : {}),
    ...(data.customData !== undefined ? { customData: data.customData } : {}),
    items: data.items.map((item, index) => {
      if (!item || !validId(item.materialId) || !validId(item.warehouseId) || !validQuantity(item.qty)
        || (item.id !== undefined && !validId(item.id))) throw new Error(`领料申请保存失败：第 ${index + 1} 条明细的物料、仓库或数量无效`)
      return {
        ...(item.id !== undefined ? { id: item.id } : {}),
        materialId: item.materialId,
        warehouseId: item.warehouseId,
        qty: item.qty,
        ...(item.remark !== undefined ? { remark: item.remark } : {})
      }
    })
  }
}

export const ProjectMaterialRequisitionApi = {
  getRequisitionPage: async (params: ProjectMaterialRequisitionPageReqVO) => {
    const result = await request.get<PageResult<ProjectMaterialRequisitionVO[]>>({ url: '/project/material-requisition/page', params })
    requireOutbound(!!result && Array.isArray(result.list) && Number.isSafeInteger(result.total) && result.total >= 0)
    return { ...result, list: result.list.map(readRequisition) }
  },

  getRequisition: async (id: string) => {
    const result = readRequisition(await request.get<ProjectMaterialRequisitionVO>({ url: '/project/material-requisition/get', params: { id } }))
    requireOutbound(result.id === normalizeWarehouseId(id), '返回领料范围不一致')
    return result
  },

  getVersionChain: async (id: string) => {
    return await request.get<ProjectMaterialRequisitionVO[]>({ url: '/project/material-requisition/version-chain', params: { id } })
  },

  getOutbound: async (id: string, warehouseId?: string): Promise<ProjectMaterialRequisitionOutboundVO> => {
    requireOutbound(validId(id) && (warehouseId === undefined || validId(warehouseId)), '查询参数无效')
    const result = await request.get<ProjectMaterialRequisitionOutboundVO>({
      url: '/project/material-requisition/outbound', params: { id, ...(warehouseId !== undefined ? { warehouseId } : {}) }, suppressBusinessError: true
    })
    return validateOutbound(result, id, warehouseId)
  },

  getOutboundPage: async (params: ProjectMaterialRequisitionOutboundPageReqVO): Promise<PageResult<ProjectMaterialRequisitionOutboundVO[]>> => {
    const { warehouseId, pageNo, pageSize, requisitionNo } = params
    if (typeof pageNo !== 'number' || typeof pageSize !== 'number') throw new Error('领料出库查询失败：查询参数无效')
    requireOutbound(validId(warehouseId) && Number.isSafeInteger(pageNo) && pageNo >= 1 && pageNo <= 2147483647
      && Number.isSafeInteger(pageSize) && pageSize >= 1 && pageSize <= 200
      && (requisitionNo === undefined || typeof requisitionNo === 'string'), '查询参数无效')
    const result = await request.get<PageResult<ProjectMaterialRequisitionOutboundVO[]>>({
      url: '/project/material-requisition/outbound-page', params: { warehouseId, pageNo, pageSize, ...(requisitionNo !== undefined ? { requisitionNo } : {}) }, suppressBusinessError: true
    })
    const page = record(result)
    requireOutbound(Array.isArray(page.list) && Number.isSafeInteger(page.total) && (page.total as number) >= 0)
    const list = page.list as unknown[]
    requireOutbound(list.length <= pageSize && list.length <= (page.total as number))
    const ids = new Set<string>()
    for (const input of list) {
      const row = validateOutbound(input, undefined, warehouseId)
      requireOutbound(row.summary.resultStatus === 'POSTED' && !ids.has(row.requisitionId))
      ids.add(row.requisitionId)
    }
    return result
  },

  createRequisition: async (data: ProjectMaterialRequisitionSaveReqVO) => {
    return await request.post<string>({ url: '/project/material-requisition/create', data: savePayload(data) })
  },

  updateRequisition: async (data: ProjectMaterialRequisitionUpdateReqVO) => {
    if (!validId(data?.id)) throw new Error('领料申请保存失败：领料申请标识无效')
    return await request.put<boolean>({ url: '/project/material-requisition/update', data: savePayload(data) })
  },

  deleteRequisition: async (id: string) => {
    return await request.delete<boolean>({ url: '/project/material-requisition/delete', params: { id } })
  },

  submitRequisition: async (data: ProjectMaterialRequisitionSubmitReqVO) => {
    return await request.post<boolean>({ url: '/project/material-requisition/submit', data })
  },

  withdrawRequisition: async (id: string, reason: string) => {
    return await request.post<boolean>({ url: '/project/material-requisition/withdraw', params: { id, reason } })
  }
}
