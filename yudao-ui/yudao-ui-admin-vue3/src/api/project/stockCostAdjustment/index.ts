import request from '@/config/axios'
import { normalizeWarehouseId } from '@/api/project/warehouse'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import type { BpmActivityNode } from '@/api/project/approvalTrace'
import { taxRateError, taxRateText } from '@/views/project/shared/taxMoney'

export type StockCostAdjustmentStatus = 'draft' | 'warehouse_pending' | 'finance_pending' | 'posted' | 'rejected'
export interface StockCostAdjustmentSource {
  sourceDocumentId: string; sourceDocumentNo: string; sourceItemId: string; purchasePlanItemId: string
  batchId: string; warehouseId: string; warehouseCode: string; warehouseName: string
  materialId: string; materialCode: string | null; materialName: string; specModel: string | null; unit: string | null
  inboundQty: string; originalUnitPrice: string; currentUnitPrice: string; currentRemainingQty: string; currentPriceVersion: number
  currentGrossUnitPrice?: string | null; currentTaxRate?: string | null; currentNetUnitPrice?: string | null
}
export interface StockCostAdjustmentSummary extends Omit<StockCostAdjustmentSource, 'currentUnitPrice' | 'currentRemainingQty' | 'currentPriceVersion' | 'currentGrossUnitPrice' | 'currentTaxRate' | 'currentNetUnitPrice'> {
  id: string; adjustmentNo: string; targetUnitPrice: string; reason: string
  taxRate?: string | null; netTargetUnitPrice?: string | null; effectiveTargetUnitPrice?: string | null
  status: StockCostAdjustmentStatus; statusName: string
  checkedUnitPrice: string | null; checkerUserId: string | null; checkerName: string | null; checkTime: string | null
  checkedGrossUnitPrice?: string | null; checkedTaxRate?: string | null; checkedNetUnitPrice?: string | null
  applicantUserId: string; applicantName: string | null; submitTime: string | null
  financeUserId: string | null; financeName: string | null; financeTime: string | null; decisionReason: string | null
  processDefinitionKey: string | null; processInstanceId: string | null
  beforeUnitPrice: string | null; beforeAmount: string | null; afterAmount: string | null; differenceAmount: string | null
  beforeGrossUnitPrice?: string | null; beforeTaxRate?: string | null; beforeNetUnitPrice?: string | null
  remainingQty: string | null; beforeRemainingAmount: string | null; afterRemainingAmount: string | null
  createTime: string; checkRound: number; checkedPriceVersion: number | null
}
export interface StockCostAdjustmentTask {
  taskId: string; taskName: string | null; taskDefinitionKey: string; canApprove: boolean; canReject: boolean
}
export interface StockCostAdjustmentActivity extends BpmActivityNode {
  [key: string]: unknown
  id: string; name: string; candidateStrategy?: number | null
  candidateUsers?: Array<{ id: string; nickname?: string; [key: string]: unknown }> | null
}
export interface StockCostAdjustmentApproval {
  [key: string]: unknown
  status?: number
  todoTask?: { id: string; signEnable?: boolean; reasonRequire?: boolean; [key: string]: unknown } | null
  activityNodes?: StockCostAdjustmentActivity[]
}
export type StockCostSnapshotValue = string | boolean | null | StockCostSnapshotValue[] | { [key: string]: StockCostSnapshotValue }
export interface StockCostAdjustmentVoucher {
  id: string; voucherNo: string; voucherType: 'RED' | 'BLUE'; sourceDocumentId: string; sourceDocumentNo: string
  sourceItemId: string; batchId: string; quantity: string; unitPrice: string; amount: string
  grossUnitPrice?: string | null; taxRate?: string | null; netUnitPrice?: string | null; netAmount?: string | null
  operatorUserId: string; operatorName: string | null; operateTime: string
}
export interface StockCostAdjustmentImpact {
  batches: StockCostImpactBatch[]; batchDetailsError: string | null
  id: string; requisitionId: string; requisitionNo: string; ownerType: 'project' | 'company'; projectId: string | null; projectName: string | null
  costLedgerId: string; sourceType: string; sourceId: string; occurDate: string; consumedQty: string
  beforeCalculationAmount: string; afterCalculationAmount: string; beforeAmount: string; afterAmount: string; differenceAmount: string
  operatorUserId: string; operatorName: string | null; operateTime: string
}
export interface StockCostImpactBatch {
  batchId: string; sourceDocumentNo: string | null; materialName: string | null; warehouseName: string | null; unit: string | null
  consumedQty: string; adjusted: boolean; beforeUnitPrice: string; afterUnitPrice: string
  beforeCalculationAmount: string; afterCalculationAmount: string; beforeAmount: string; afterAmount: string; differenceAmount: string
}
export interface StockCostAdjustmentLog {
  id: string; actionType: string; actionName: string; reason: string | null
  operatorUserId: string; operatorName: string | null; operateTime: string
  beforeSnapshot: Record<string, StockCostSnapshotValue>; afterSnapshot: Record<string, StockCostSnapshotValue>
}
export interface StockCostImpactPreview {
  beforeInventoryAmount: string; afterInventoryAmount: string; inventoryDifferenceAmount: string
  impacts: Omit<StockCostAdjustmentImpact, 'id' | 'operatorUserId' | 'operatorName' | 'operateTime'>[]
}
export interface StockCostAdjustmentDetail extends StockCostAdjustmentSummary {
  requestKey: string; currentUnitPrice: string; currentRemainingQty: string; currentPriceVersion: number
  currentGrossUnitPrice?: string | null; currentTaxRate?: string | null; currentNetUnitPrice?: string | null
  canUpdate: boolean; canSubmit: boolean; task: StockCostAdjustmentTask | null; approvalDetail: StockCostAdjustmentApproval | null
  nextApprovalNodes: StockCostAdjustmentActivity[] | null
  vouchers: StockCostAdjustmentVoucher[]; impacts: StockCostAdjustmentImpact[]; logs: StockCostAdjustmentLog[]
  impactPreview: StockCostImpactPreview | null
}
export interface StockCostAdjustmentSaveRequest {
  id?: string; requestKey: string; sourceDocumentId: string; sourceItemId: string; warehouseId: string; targetUnitPrice: string; reason: string
  taxRate?: string
}
export interface StockCostAdjustmentSubmitRequest { adjustmentId: string; startUserSelectAssignees?: Record<string, string[]> }
export interface StockCostAdjustmentActionRequest {
  adjustmentId: string; taskId: string; reason?: string; signPicUrl?: string; attachments?: string[]; nextAssignees?: Record<string, string[]>
}
export interface StockCostAdjustmentPageRequest {
  pageNo: number; pageSize: number; adjustmentNo?: string; sourceDocumentNo?: string; warehouseId?: string; batchId?: string; materialName?: string; status?: StockCostAdjustmentStatus
}

const url = '/project/stock-cost-adjustment'
const statuses: Record<StockCostAdjustmentStatus, string> = { draft: '草稿', warehouse_pending: '待仓库核对', finance_pending: '待财务审核', posted: '已入账', rejected: '已拒绝' }
const requireCost = (condition: boolean, reason = '返回数据格式异常'): void => {
  if (!condition) throw new Error('库存成本调整失败：' + reason)
}
const record = (value: unknown): Record<string, unknown> => {
  requireCost(!!value && typeof value === 'object' && !Array.isArray(value))
  return value as Record<string, unknown>
}
const text = (value: unknown): value is string => typeof value === 'string' && !!value.trim()
const nullableText = (value: unknown) => value === null || typeof value === 'string'
const id = (value: unknown): value is string => typeof value === 'string' && !!normalizeWarehouseId(value)
const version = (value: unknown) => typeof value === 'number' && Number.isSafeInteger(value) && value >= 0
const decimal = (value: unknown, integers: number, scale: number, signed = false): value is string => {
  if (typeof value !== 'string') return false
  return new RegExp('^' + (signed ? '-?' : '') + '(?:0|[1-9]\\d{0,' + (integers - 1) + '})(?:\\.\\d{1,' + scale + '})?$').test(value)
}
const positive = (value: unknown) => typeof value === 'string' && !value.startsWith('-') && /[1-9]/.test(value)
const optionalRate = (value: unknown) => value == null || (decimal(value, 3, 8) && !taxRateError(value))
const optionalPrice = (value: unknown) => value == null || decimal(value, 16, 8)
const date = (value: unknown) => typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value) && formatDisplayDate(value, '') === value
const time = (value: unknown) => typeof value === 'string' && /^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$/.test(value) && formatDisplayDateTime(value, '') === value
const fields = (row: Record<string, unknown>, keys: string[], valid: (value: unknown) => boolean) => requireCost(keys.every(key => valid(row[key])))
const impactBatches = (impact: Record<string, unknown>, targetBatchId: unknown, historical: boolean) => {
  requireCost(Array.isArray(impact.batches) && (impact.batchDetailsError === null || historical && text(impact.batchDetailsError)))
  const rows = impact.batches as unknown[]
  if (impact.batchDetailsError !== null) { requireCost(rows.length === 0); return }
  requireCost(rows.length > 0)
  const seen = new Set<string>(); let adjusted = 0
  for (const input of rows) {
    const row = record(input)
    requireCost(id(row.batchId) && !seen.has(row.batchId as string)); seen.add(row.batchId as string)
    fields(row, ['sourceDocumentNo', 'materialName', 'warehouseName', 'unit'], nullableText)
    requireCost(typeof row.adjusted === 'boolean' && row.adjusted === (row.batchId === targetBatchId))
    if (row.adjusted) adjusted++
    requireCost(decimal(row.consumedQty, 14, 4) && positive(row.consumedQty))
    fields(row, ['beforeUnitPrice', 'afterUnitPrice'], value => decimal(value, 16, 8))
    fields(row, ['beforeCalculationAmount', 'afterCalculationAmount'], value => decimal(value, 30, 12))
    fields(row, ['beforeAmount', 'afterAmount'], value => decimal(value, 30, 8))
    requireCost(decimal(row.differenceAmount, 30, 8, true))
  }
  requireCost(adjusted === 1)
}
const status = (row: Record<string, unknown>) => requireCost(typeof row.status === 'string' && Object.hasOwn(statuses, row.status) && row.statusName === statuses[row.status as StockCostAdjustmentStatus])
const source = (row: Record<string, unknown>) => {
  fields(row, ['sourceDocumentId', 'sourceItemId', 'purchasePlanItemId', 'batchId', 'warehouseId', 'materialId'], id)
  fields(row, ['sourceDocumentNo', 'warehouseCode', 'warehouseName', 'materialName'], text)
  fields(row, ['materialCode', 'unit'], nullableText)
  requireCost(nullableText(row.specModel) && decimal(row.inboundQty, 14, 4) && positive(row.inboundQty) && decimal(row.originalUnitPrice, 16, 8))
}
const current = (row: Record<string, unknown>) => {
  requireCost(decimal(row.currentUnitPrice, 16, 8) && decimal(row.currentRemainingQty, 14, 4) && version(row.currentPriceVersion))
  fields(row, ['currentGrossUnitPrice', 'currentNetUnitPrice'], optionalPrice)
  if (typeof row.currentTaxRate === 'string') {
    const rate = row.currentTaxRate
    const scientific = /^(?:0|[1-9]\d*)(?:\.(\d+))?[eE]([+-]?\d{1,2})$/.exec(rate)
    // 来源查询可能返回 BigDecimal 科学计数法，转成普通小数前校验原始精度。
    if (scientific && (scientific[1]?.length ?? 0) - Number(scientific[2]) <= 8) {
      row.currentTaxRate = taxRateText(rate)
    }
  }
  requireCost(optionalRate(row.currentTaxRate))
}
const summary = (input: unknown): Record<string, unknown> => {
  const row = record(input); source(row); status(row)
  fields(row, ['id', 'applicantUserId'], id); fields(row, ['adjustmentNo', 'reason'], text)
  requireCost(decimal(row.targetUnitPrice, 16, 8) && positive(row.targetUnitPrice) && time(row.createTime) && version(row.checkRound))
  fields(row, ['netTargetUnitPrice', 'effectiveTargetUnitPrice', 'checkedGrossUnitPrice', 'checkedNetUnitPrice', 'beforeGrossUnitPrice', 'beforeNetUnitPrice'], optionalPrice)
  fields(row, ['taxRate', 'checkedTaxRate', 'beforeTaxRate'], optionalRate)
  fields(row, ['checkerUserId', 'financeUserId'], value => value === null || id(value))
  fields(row, ['applicantName', 'checkerName', 'financeName', 'decisionReason', 'processDefinitionKey', 'processInstanceId'], nullableText)
  fields(row, ['checkTime', 'submitTime', 'financeTime'], value => value === null || time(value))
  fields(row, ['checkedUnitPrice', 'beforeUnitPrice'], value => value === null || decimal(value, 16, 8))
  fields(row, ['beforeAmount', 'afterAmount', 'beforeRemainingAmount', 'afterRemainingAmount'], value => value === null || decimal(value, 30, 12))
  requireCost((row.differenceAmount === null || decimal(row.differenceAmount, 30, 12, true)) && (row.remainingQty === null || decimal(row.remainingQty, 14, 4)) && (row.checkedPriceVersion === null || version(row.checkedPriceVersion)))
  return row
}
const audit = (row: Record<string, unknown>) => requireCost(id(row.operatorUserId) && nullableText(row.operatorName) && time(row.operateTime))
const snapshot = (value: unknown): boolean => value === null || typeof value === 'string' || typeof value === 'boolean'
  || (Array.isArray(value) ? value.every(snapshot) : !!value && typeof value === 'object' && Object.values(value).every(snapshot))
const approval = (input: unknown) => {
  if (input === null) return
  const value = record(input)
  if (value.status != null) requireCost(typeof value.status === 'number' && Number.isSafeInteger(value.status))
  if (value.todoTask != null) {
    const task = record(value.todoTask); requireCost(text(task.id))
    fields(task, ['signEnable', 'reasonRequire'], flag => flag == null || typeof flag === 'boolean')
  }
  if (value.activityNodes != null) {
    requireCost(Array.isArray(value.activityNodes))
    for (const input of value.activityNodes as unknown[]) {
      const node = record(input); requireCost(text(node.id) && text(node.name))
      if (node.candidateStrategy != null) requireCost(typeof node.candidateStrategy === 'number' && Number.isSafeInteger(node.candidateStrategy))
      if (node.candidateUsers != null) {
        requireCost(Array.isArray(node.candidateUsers))
        for (const person of node.candidateUsers as unknown[]) requireCost(id(record(person).id))
      }
    }
  }
}
export const readStockCostAdjustmentDetail = (input: unknown, expectedId?: string): StockCostAdjustmentDetail => {
  const row = summary(input); current(row)
  if (expectedId !== undefined) requireCost(id(expectedId) && row.id === expectedId, '返回申请与当前单据不一致')
  requireCost(text(row.requestKey) && typeof row.canUpdate === 'boolean' && typeof row.canSubmit === 'boolean')
  requireCost(row.status === 'draft' || (!row.canUpdate && !row.canSubmit))
  if (row.task !== null) {
    const task = record(row.task)
    requireCost(text(task.taskId) && nullableText(task.taskName) && text(task.taskDefinitionKey) && typeof task.canApprove === 'boolean' && typeof task.canReject === 'boolean')
  }
  approval(row.approvalDetail)
  requireCost(row.nextApprovalNodes === null || Array.isArray(row.nextApprovalNodes))
  if (row.nextApprovalNodes !== null) approval({ activityNodes: row.nextApprovalNodes })
  fields(row, ['vouchers', 'impacts', 'logs'], Array.isArray)
  if (['draft', 'warehouse_pending', 'finance_pending'].includes(String(row.status))) {
    const preview = record(row.impactPreview)
    fields(preview, ['beforeInventoryAmount', 'afterInventoryAmount'], value => decimal(value, 30, 12))
    requireCost(decimal(preview.inventoryDifferenceAmount, 30, 12, true) && Array.isArray(preview.impacts), '预计成本影响读取失败')
    for (const input of preview.impacts as unknown[]) {
      const impact = record(input)
      impactBatches(impact, row.batchId, false)
      fields(impact, ['requisitionId', 'costLedgerId', 'sourceId'], id)
      fields(impact, ['requisitionNo', 'sourceType'], text)
      requireCost(impact.ownerType === 'project' ? id(impact.projectId) : impact.ownerType === 'company' && impact.projectId === null)
      requireCost(nullableText(impact.projectName) && date(impact.occurDate) && decimal(impact.consumedQty, 14, 4) && positive(impact.consumedQty))
      fields(impact, ['beforeCalculationAmount', 'afterCalculationAmount'], value => decimal(value, 30, 12))
      fields(impact, ['beforeAmount', 'afterAmount'], value => decimal(value, 30, 8))
      requireCost(decimal(impact.differenceAmount, 30, 8, true))
    }
  } else requireCost(row.impactPreview === null)
  for (const input of row.vouchers as unknown[]) {
    const v = record(input); fields(v, ['id', 'sourceDocumentId', 'sourceItemId', 'batchId'], id)
    fields(v, ['voucherNo', 'sourceDocumentNo'], text); audit(v)
    requireCost(decimal(v.quantity, 14, 4, true) && decimal(v.unitPrice, 16, 8) && decimal(v.amount, 30, 12, true))
    fields(v, ['grossUnitPrice', 'netUnitPrice'], optionalPrice)
    requireCost(optionalRate(v.taxRate) && (v.netAmount == null || decimal(v.netAmount, 30, 12, true)))
    requireCost(v.batchId === row.batchId && v.sourceItemId === row.sourceItemId && v.sourceDocumentId === row.sourceDocumentId)
    const red = v.voucherType === 'RED'
    requireCost(red ? (String(v.quantity).startsWith('-') && positive(String(v.quantity).slice(1)) && (!positive(v.amount) || String(v.amount).startsWith('-')))
      : v.voucherType === 'BLUE' && positive(v.quantity) && positive(v.unitPrice) && positive(v.amount))
  }
  for (const input of row.impacts as unknown[]) {
    const impact = record(input); fields(impact, ['id', 'requisitionId', 'costLedgerId', 'sourceId'], id)
    impactBatches(impact, row.batchId, true)
    fields(impact, ['requisitionNo', 'sourceType'], text); audit(impact)
    requireCost(impact.ownerType === 'project' ? id(impact.projectId) : impact.ownerType === 'company' && impact.projectId === null)
    requireCost(nullableText(impact.projectName) && date(impact.occurDate) && decimal(impact.consumedQty, 14, 4))
    fields(impact, ['beforeCalculationAmount', 'afterCalculationAmount'], value => decimal(value, 30, 12))
    fields(impact, ['beforeAmount', 'afterAmount'], value => decimal(value, 30, 8))
    requireCost(decimal(impact.differenceAmount, 30, 8, true))
  }
  for (const input of row.logs as unknown[]) {
    const log = record(input); requireCost(id(log.id) && text(log.actionType) && text(log.actionName) && nullableText(log.reason)); audit(log)
    requireCost(snapshot(record(log.beforeSnapshot)) && snapshot(record(log.afterSnapshot)))
  }
  return row as unknown as StockCostAdjustmentDetail
}
const pick = (input: object, keys: string[]) => {
  const row = input as Record<string, unknown>
  return Object.fromEntries(keys.filter(key => row[key] !== undefined).map(key => [key, row[key]]))
}
const pageParams = (input: StockCostAdjustmentPageRequest) => {
  requireCost(Number.isSafeInteger(input.pageNo) && input.pageNo > 0 && input.pageNo <= 2147483647 && Number.isSafeInteger(input.pageSize) && input.pageSize > 0 && input.pageSize <= 100, '查询参数无效')
  if (input.warehouseId !== undefined) requireCost(id(input.warehouseId), '查询参数无效')
  if (input.batchId !== undefined) requireCost(id(input.batchId), '批次查询参数无效')
  if (input.status !== undefined) requireCost(Object.hasOwn(statuses, input.status), '查询参数无效')
  for (const key of ['adjustmentNo', 'sourceDocumentNo', 'materialName'] as const) if (input[key] !== undefined) requireCost(typeof input[key] === 'string', '查询参数无效')
  return pick(input, ['pageNo', 'pageSize', 'adjustmentNo', 'sourceDocumentNo', 'warehouseId', 'batchId', 'materialName', 'status'])
}
const page = async <T>(path: string, input: StockCostAdjustmentPageRequest, read: (input: unknown) => unknown): Promise<PageResult<T[]>> => {
  const result = await request.get<unknown>({ url: url + path, params: pageParams(input), suppressBusinessError: true })
  const value = record(result)
  requireCost(Array.isArray(value.list) && version(value.total) && (value.list as unknown[]).length <= input.pageSize && (value.list as unknown[]).length <= (value.total as number))
  for (const inputRow of value.list as unknown[]) {
    read(inputRow)
    const row = record(inputRow)
    requireCost(input.warehouseId === undefined || row.warehouseId === input.warehouseId, '返回记录不属于所选仓库')
    requireCost(input.batchId === undefined || row.batchId === input.batchId, '返回记录不属于所选批次')
  }
  return result as PageResult<T[]>
}
const save = (input: StockCostAdjustmentSaveRequest, update: boolean) => {
  requireCost(update ? id(input.id) : input.id === undefined, '保存参数无效')
  requireCost(id(input.sourceDocumentId) && id(input.sourceItemId) && id(input.warehouseId), '保存参数无效')
  requireCost(typeof input.requestKey === 'string' && /^[A-Za-z0-9:_-]{1,64}$/.test(input.requestKey), '请求幂等键无效，最多64个字符')
  requireCost(decimal(input.targetUnitPrice, 16, 8) && positive(input.targetUnitPrice), '正式单价必须大于0且最多8位小数')
  if (input.taxRate !== undefined) requireCost(typeof input.taxRate === 'string' && !taxRateError(input.taxRate), '税率须为 0 至 100，最多保留 8 位小数')
  requireCost(text(input.reason) && input.reason.length <= 500, '调整原因必须为1至500个字符')
  const payload = { ...input, taxRate: input.taxRate === undefined ? undefined : taxRateText(input.taxRate) }
  return pick(payload, ['id', 'requestKey', 'sourceDocumentId', 'sourceItemId', 'warehouseId', 'targetUnitPrice', 'taxRate', 'reason'])
}
const people = (input: unknown) => {
  const value = record(input)
  requireCost(Object.entries(value).every(([key, ids]) => text(key) && Array.isArray(ids) && ids.every(id)), '办理人选择无效')
}
const action = (input: StockCostAdjustmentActionRequest) => {
  requireCost(id(input.adjustmentId) && text(input.taskId), '审批参数无效')
  for (const field of ['reason', 'signPicUrl'] as const) if (input[field] !== undefined) requireCost(typeof input[field] === 'string', '审批参数无效')
  if (input.attachments !== undefined) requireCost(Array.isArray(input.attachments) && input.attachments.every(text), '审批参数无效')
  if (input.nextAssignees !== undefined) people(input.nextAssignees)
  return pick(input, ['adjustmentId', 'taskId', 'reason', 'signPicUrl', 'attachments', 'nextAssignees'])
}
const detail = async (path: string, value: string) => {
  requireCost(id(value), '查询参数无效')
  const result = await request.get<unknown>({ url: url + path, params: { id: value }, suppressBusinessError: true })
  return readStockCostAdjustmentDetail(result, value)
}
export const ProjectStockCostAdjustmentApi = {
  getPage: (params: StockCostAdjustmentPageRequest) => page<StockCostAdjustmentSummary>('/page', params, summary),
  getSourcePage: (params: StockCostAdjustmentPageRequest) => page<StockCostAdjustmentSource>('/source-page', { pageNo: params.pageNo, pageSize: params.pageSize, sourceDocumentNo: params.sourceDocumentNo, warehouseId: params.warehouseId, batchId: params.batchId, materialName: params.materialName }, input => { const row = record(input); source(row); current(row) }),
  getDetail: (id: string) => detail('/get', id),
  getSubmitPreview: async (id: string) => { const value = await detail('/submit-preview', id); requireCost(value.approvalDetail !== null, '未返回提交预览'); return value },
  getNextApprovalNodes: async (idValue: string, taskId: string): Promise<StockCostAdjustmentDetail> => {
    requireCost(id(idValue) && text(taskId), '查询参数无效')
    const result = await request.get<unknown>({ url: url + '/next-approval-nodes', params: { id: idValue, taskId }, suppressBusinessError: true })
    const value = readStockCostAdjustmentDetail(result, idValue)
    requireCost(value.nextApprovalNodes !== null, '未返回下一审批节点')
    requireCost(value.task?.taskId === taskId, '返回任务与当前任务不一致')
    return value
  },
  create: async (data: StockCostAdjustmentSaveRequest): Promise<string> => {
    const result = await request.post<unknown>({ url: url + '/create', data: save(data, false), suppressBusinessError: true })
    requireCost(id(result), '未确认保存结果'); return result as string
  },
  deleteDraft: async (value: string): Promise<true> => {
    requireCost(id(value), '调整单编号无效')
    const result = await request.delete<unknown>({ url: url + '/delete', params: { id: value }, suppressBusinessError: true })
    requireCost(result === true, '未确认删除结果'); return true
  },
  update: async (data: StockCostAdjustmentSaveRequest): Promise<true> => {
    const result = await request.put<unknown>({ url: url + '/update', data: save(data, true), suppressBusinessError: true })
    requireCost(result === true, '未确认保存结果'); return true
  },
  submit: async (data: StockCostAdjustmentSubmitRequest): Promise<string> => {
    requireCost(id(data.adjustmentId), '提交参数无效')
    if (data.startUserSelectAssignees !== undefined) people(data.startUserSelectAssignees)
    const result = await request.post<unknown>({ url: url + '/submit', data: pick(data, ['adjustmentId', 'startUserSelectAssignees']), suppressBusinessError: true })
    requireCost(text(result), '未确认提交结果'); return result as string
  },
  approve: async (data: StockCostAdjustmentActionRequest): Promise<{ status: StockCostAdjustmentStatus; statusName: string }> => {
    const result = record(await request.put<unknown>({ url: url + '/approve', data: action(data), suppressBusinessError: true }))
    status(result); requireCost(['warehouse_pending', 'finance_pending', 'posted'].includes(result.status as string), '未确认审批结果')
    return result as unknown as { status: StockCostAdjustmentStatus; statusName: string }
  },
  reject: async (data: StockCostAdjustmentActionRequest): Promise<true> => {
    const result = await request.put<unknown>({ url: url + '/reject', data: action(data), suppressBusinessError: true })
    requireCost(result === true, '未确认审批结果'); return true
  }
}
