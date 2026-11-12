import request from '@/config/axios'
import { normalizeWarehouseId } from '@/api/project/warehouse'

export type InboundReversalSourceType = 'project_purchase_inbound' | 'product_inbound'
export interface InboundReversalContext {
  sourceType: InboundReversalSourceType
  sourceDocumentId: string
  warehouseId: string
}
export interface InboundReversalApplication extends InboundReversalContext {
  id: string
  sourceNo: string
  warehouseName?: string
  projectId?: string
  reason: string
  applicantUserId?: string
  applicantUserName?: string
  submitTime?: string | number | number[]
  processDefinitionKey?: string
  processInstanceId?: string
  approvalStatus: 'processing' | 'approved' | 'rejected'
  decisionUserId?: string
  decisionUserName?: string
  decisionReason?: string
  decisionTime?: string | number | number[]
}
export interface InboundReversalDetail {
  application: InboundReversalApplication
  history: InboundReversalApplication[]
}
export const inboundReversalSourceType = (type: unknown): InboundReversalSourceType => {
  if (type === 'purchase') return 'project_purchase_inbound'
  if (type === 'acceptance') return 'product_inbound'
  throw new Error('入库数量冲销失败：原入库类型无效')
}
const requiredId = (value: unknown): string => {
  const id = normalizeWarehouseId(value)
  if (!id) throw new Error('入库数量冲销失败：原单、申请或仓库标识无效')
  return id
}
const context = (data: InboundReversalContext): InboundReversalContext => {
  if (!['project_purchase_inbound', 'product_inbound'].includes(data.sourceType)) throw new Error('入库数量冲销失败：原入库类型无效')
  return { sourceType: data.sourceType, sourceDocumentId: requiredId(data.sourceDocumentId), warehouseId: requiredId(data.warehouseId) }
}
const readApplication = (data: InboundReversalApplication): InboundReversalApplication => {
  if (!data || typeof data.sourceNo !== 'string' || !data.sourceNo.trim() || typeof data.reason !== 'string'
    || !['processing', 'approved', 'rejected'].includes(data.approvalStatus)) throw new Error('入库数量冲销查询失败：申请记录不完整，请重新查询')
  return { ...data, ...context(data), id: requiredId(data.id) }
}
const readHistory = (data: InboundReversalApplication[], expected: InboundReversalContext): InboundReversalApplication[] => {
  if (!Array.isArray(data)) throw new Error('入库数量冲销查询失败：未返回完整申请历史，请重新查询')
  return data.map(item => {
    const record = readApplication(item)
    if (record.sourceType !== expected.sourceType || record.sourceDocumentId !== expected.sourceDocumentId || record.warehouseId !== expected.warehouseId)
      throw new Error('入库数量冲销查询失败：申请记录与原单或当前仓库不一致')
    return record
  })
}
export const readInboundReversalDetail = (data: InboundReversalDetail, id: string): InboundReversalDetail => {
  const application = readApplication(data?.application)
  if (application.id !== requiredId(id)) throw new Error('入库数量冲销查询失败：申请记录不一致')
  const history = readHistory(data.history, application)
  if (!history.some(item => item.id === application.id)) throw new Error('入库数量冲销查询失败：本次申请历史不完整')
  return { application, history }
}
export const InboundReversalApi = {
  submit: async (data: InboundReversalContext & { requestKey: string; reason: string }): Promise<string> => {
    const result = await request.post<string>({ url: '/project/inbound-reversal/submit', data: { ...context(data), requestKey: data.requestKey, reason: data.reason }, suppressBusinessError: true })
    return requiredId(result)
  },
  history: async (params: InboundReversalContext): Promise<InboundReversalApplication[]> => {
    const expected = context(params)
    const data = await request.get<InboundReversalApplication[]>({ url: '/project/inbound-reversal/history', params: expected, suppressBusinessError: true })
    return readHistory(data, expected)
  },
  get: async (id: string, warehouseId: string): Promise<InboundReversalDetail> => {
    const params = { id: requiredId(id), warehouseId: requiredId(warehouseId) }
    const data = await request.get<InboundReversalDetail>({ url: '/project/inbound-reversal/get', params, suppressBusinessError: true })
    const detail = readInboundReversalDetail(data, params.id)
    if (detail.application.warehouseId !== params.warehouseId) throw new Error('入库数量冲销查询失败：申请记录与当前仓库不一致')
    return detail
  }
}
