import request from '@/config/axios'
import type { ProjectPlanPurchaseItem } from '@/api/project/planApproval'
import { normalizeWarehouseId } from '@/api/project/warehouse'

export type PurchaseOwnerType = 'PROJECT' | 'COMPANY'
export interface PurchaseSourceOption { id: string; planNo: string }
export interface PurchaseCapacity extends ProjectPlanPurchaseItem {
  id: string
  projectId?: string
  projectName?: string
  receivedQty: string | null
  remainingQty: string | null
}
export interface PurchaseSourceOwner {
  id?: string
  ownerType: PurchaseOwnerType
  projectName: string
  fullyReceived?: boolean | null
}
export interface PurchaseInboundItem {
  id?: string
  planItemId: string
  warehouseId: string
  warehouseCode?: string
  warehouseName?: string
  projectId?: string
  projectName?: string
  materialId?: string
  materialName?: string
  unit?: string
  qty: string
  unitPrice?: string
  amount?: string
  specModel?: string | null
  batchId?: string | null
  batchSpecModel?: string | null
  originalUnitPrice?: string | null
  effectiveUnitPrice?: string | null
  priceVersion?: number | null
}
export interface PurchaseInbound {
  warehouseId: string
  id?: string
  inboundNo: string
  ownerType: PurchaseOwnerType
  projectId?: string | null
  projectName?: string
  planApprovalId: string
  planNo?: string
  inboundDate: string
  confirmUserId?: string | number | null
  confirmUserName?: string | null
  confirmTime?: string | number | number[] | null
  remark?: string
  status?: string
  batchStatus?: 'NOT_CONFIRMED' | 'RECORDED' | 'NO_BATCH_RECORD'
  purchaseSourceVerified?: boolean
  items: PurchaseInboundItem[]
}
const url = '/project/purchase-inbound'
const readId = (value: unknown, node: string): string => {
  const id = normalizeWarehouseId(value)
  if (!id) throw new Error(`${node}：标识无效`)
  return id
}
const readQuantity = (value: unknown, positive: boolean, node: string): string => {
  const text = typeof value === 'string' ? value : typeof value === 'number' && Number.isSafeInteger(value) ? String(value) : ''
  if (!/^(?:0|[1-9]\d{0,13})(?:\.0{1,4})?$/.test(text) || (positive && BigInt(text.split('.')[0]) <= 0n)) throw new Error(`${node}：数量必须为${positive ? '正' : '非负'}整数，最多14位整数`)
  return text.split('.')[0]
}
const requireOwner = (ownerType: PurchaseOwnerType, node: string) => {
  if (ownerType !== 'PROJECT' && ownerType !== 'COMPANY') throw new Error(`${node}：采购归属无效`)
}
const validateDetailBatch = (data: PurchaseInbound, node: string) => {
  if (data.batchStatus !== 'NOT_CONFIRMED' && data.batchStatus !== 'RECORDED' && data.batchStatus !== 'NO_BATCH_RECORD') throw new Error(`${node}：批次状态无效`)
  if (data.status !== 'draft' && data.status !== 'confirmed' && data.status !== 'reversed') throw new Error(`${node}：原单状态无效`)
  if ((data.status === 'draft') !== (data.batchStatus === 'NOT_CONFIRMED')) throw new Error(`${node}：原单与批次状态不一致`)
  for (const item of data.items) {
    if (!item || typeof item !== 'object' || Array.isArray(item)) throw new Error(`${node}：批次明细无效`)
    if ([item.specModel, item.batchSpecModel].some(value => value != null && typeof value !== 'string')) throw new Error(`${node}：规格格式无效`)
    if (data.batchStatus !== 'RECORDED') {
      if ([item.batchId, item.batchSpecModel, item.originalUnitPrice, item.effectiveUnitPrice, item.priceVersion].some(value => value != null)) throw new Error(`${node}：无批次状态不应包含批次事实`)
      continue
    }
    if (typeof item.batchId !== 'string' || !normalizeWarehouseId(item.batchId)) throw new Error(`${node}：批次标识无效`)
    if ([item.originalUnitPrice, item.effectiveUnitPrice].some(value => typeof value !== 'string' || !/^\d{1,16}(?:\.\d{1,8})?$/.test(value))) throw new Error(`${node}：批次价格必须为最多16位整数和8位小数的非负字符串`)
    if (typeof item.priceVersion !== 'number' || !Number.isSafeInteger(item.priceVersion) || item.priceVersion < 0) throw new Error(`${node}：批次价格版本无效`)
  }
}
const saveData = (data: PurchaseInbound) => {
  const node = '采购入库保存失败'
  requireOwner(data.ownerType, node)
  const writeId = (value: unknown) => {
    if (typeof value !== 'string') throw new Error(`${node}：标识必须为字符串`)
    return readId(value, node)
  }
  if (!Array.isArray(data.items) || !data.items.length || data.items.length > 500) throw new Error(`${node}：入库明细无效`)
  return {
    ...(data.id == null ? {} : { id: writeId(data.id) }), warehouseId: writeId(data.warehouseId), inboundNo: data.inboundNo,
    ownerType: data.ownerType, ...(data.ownerType === 'PROJECT' ? { projectId: writeId(data.projectId) } : {}),
    planApprovalId: writeId(data.planApprovalId), inboundDate: data.inboundDate, remark: data.remark,
    items: data.items.map(item => ({ planItemId: writeId(item.planItemId), warehouseId: writeId(item.warehouseId), qty: readQuantity(item.qty, true, node) }))
  }
}
export const PurchaseInboundApi = {
  page: (params: { pageNo: number; pageSize: number; warehouseId?: string; projectId?: string; inboundNo?: string; status?: string }) => request.get<PageResult<PurchaseInbound[]>>({ url: `${url}/page`, params }),
  get: async (id: string, suppressBusinessError = false): Promise<PurchaseInbound> => {
    const node = '采购入库详情加载失败'
    const data = await request.get<PurchaseInbound>({ url: `${url}/get`, params: { id }, suppressBusinessError })
    if (!data || !Array.isArray(data.items)) throw new Error(`${node}：返回明细无效`)
    requireOwner(data.ownerType, node)
    if (data.ownerType === 'COMPANY' && data.projectId != null) throw new Error(`${node}：公司归属不应包含项目`)
    validateDetailBatch(data, node)
    return { ...data, id: readId(data.id, node), ...(data.warehouseId == null ? {} : { warehouseId: readId(data.warehouseId, node) }), projectId: data.ownerType === 'PROJECT' ? readId(data.projectId, node) : data.projectId,
      planApprovalId: readId(data.planApprovalId, node), items: data.items.map(item => ({ ...item, ...(item.id == null ? {} : { id: readId(item.id, node) }), planItemId: readId(item.planItemId, node), warehouseId: readId(item.warehouseId, node), ...(item.materialId == null ? {} : { materialId: readId(item.materialId, node) }), qty: readQuantity(item.qty, true, node) })) }
  },
  companySourcePage: async (params: { pageNo: number; pageSize: number; planNo?: string }): Promise<PageResult<PurchaseSourceOption[]>> => {
    const node = '公司采购来源加载失败'
    const data = await request.get<PageResult<PurchaseSourceOption[]>>({ url: `${url}/company-source-page`, params: { pageNo: params.pageNo, pageSize: params.pageSize, planNo: params.planNo } })
    if (!data || !Array.isArray(data.list) || !Number.isSafeInteger(data.total) || data.total < 0) throw new Error(`${node}：分页数据无效`)
    return { list: data.list.map(item => {
      if (typeof item?.planNo !== 'string' || !item.planNo.trim()) throw new Error(`${node}：采购单号未返回`)
      return { id: readId(item.id, node), planNo: item.planNo }
    }), total: data.total }
  },
  planProjects: async (planApprovalId: string, ownerType: PurchaseOwnerType, includeReceiptStatus = false): Promise<PurchaseSourceOwner[]> => {
    const node = '采购归属加载失败'
    requireOwner(ownerType, node)
    const data = await request.get<PurchaseSourceOwner[]>({
      url: `${url}/plan-projects`,
      params: { planApprovalId, ownerType, ...(includeReceiptStatus && ownerType === 'PROJECT' ? { includeReceiptStatus: true } : {}) }
    })
    if (!Array.isArray(data)) throw new Error(`${node}：归属数据无效`)
    return data.filter(item => item.ownerType === ownerType).map(item => ({ ...item, ...(ownerType === 'PROJECT' ? { id: readId(item.id, node) } : {}) }))
  },
  planItems: async (planApprovalId: string, projectId: string | undefined, ownerType: PurchaseOwnerType): Promise<PurchaseCapacity[]> => {
    const node = '采购明细加载失败'
    requireOwner(ownerType, node)
    const data = await request.get<PurchaseCapacity[]>({ url: `${url}/plan-items`, params: { planApprovalId, ...(ownerType === 'PROJECT' ? { projectId } : {}), ownerType } })
    if (!Array.isArray(data)) throw new Error(`${node}：明细数据无效`)
    return data.map(item => ({ ...item, id: readId(item.id, node), ...(item.materialId == null ? {} : { materialId: readId(item.materialId, node) }), ...(item.projectId == null ? {} : { projectId: readId(item.projectId, node) }), qty: readQuantity(item.qty, true, node), receivedQty: item.receivedQty == null ? null : readQuantity(item.receivedQty, false, node), remainingQty: item.remainingQty == null ? null : readQuantity(item.remainingQty, false, node) }))
  },
  create: async (data: PurchaseInbound) => readId(await request.post<string | number>({ url: `${url}/create`, data: saveData(data) }), '采购入库保存失败'),
  update: (data: PurchaseInbound) => request.put<boolean>({ url: `${url}/update`, data: saveData(data) }),
  delete: (id: string) => request.delete<boolean>({ url: `${url}/delete`, params: { id } }),
  confirm: (id: string) => request.post<boolean>({ url: `${url}/confirm`, params: { id } }),
  reverse: (id: string, reason: string) => request.post<boolean>({ url: `${url}/reverse`, params: { id, reason } })
}
