import type { OutsourcingRow, OutsourcingType, ReconciliationAmounts } from '@/api/outsourcing'

export const effectiveReconciliationPayable = (row: ReconciliationAmounts) =>
  row.effectivePayableAmount ?? row.finalNetPayableAmount ?? row.finalPayableAmount ?? row.payableAmount ?? row.serviceGrossAmount

export type OutsourcingAction = 'update' | 'delete' | 'release' | 'cancel' | 'confirm' | 'reverse' | 'disable'
export const outsourcingActionLabels: Record<OutsourcingAction, string> = {
  update: '编辑', delete: '删除', release: '发布', cancel: '取消订单', confirm: '确认', reverse: '冲销', disable: '停用'
}

export function outsourcingActions(type: OutsourcingType, row: Pick<OutsourcingRow, 'status' | 'virtualFlow'>, allowed: (permission: string) => boolean): OutsourcingAction[] {
  let actions: OutsourcingAction[] = []
  if (type === 'vendor') {
    if (row.status === 'ACTIVE' || row.status === 'DISABLED') actions = ['update', 'delete', ...(row.status === 'ACTIVE' ? ['disable' as const] : [])]
  } else if (row.virtualFlow === true) {
    if (row.status === 'DRAFT') actions = type === 'order' ? ['update', 'delete', 'release', 'cancel'] : ['update', 'delete', 'confirm']
    else if (type === 'order' && row.status === 'RELEASED') actions = ['cancel']
    else if (type !== 'order' && row.status === 'CONFIRMED') actions = ['reverse']
  }
  return actions.filter(action => allowed(`project:outsourcing-${type}:${action === 'disable' ? 'update' : action}`))
}

export function normalizeOutsourcingReason(reason: string): string {
  const value = reason.trim()
  if (!value) throw new Error('外协操作：请填写操作原因')
  if ([...value].length > 500) throw new Error('外协操作：原因不能超过500字')
  return value
}

export function requireOutsourcingSuccess(result: unknown): void {
  if (result !== true) throw new Error('外协操作：服务未确认成功，请刷新核对后重试')
}

export function outsourcingUpdatePayload(type: OutsourcingType, id: string, data: Record<string, unknown>): Record<string, unknown> {
  if (type === 'vendor' || type === 'order') return { ...data, id }
  const common = { id, requestId: data.requestId, remark: data.remark }
  if (type === 'reconciliation') {
    if (data.finalPayableAmount !== undefined) return { ...common, finalPayableAmount: data.finalPayableAmount, finalTaxRate: data.finalTaxRate }
    return { ...common, adjustmentAmount: data.adjustmentAmount, adjustmentReason: data.adjustmentReason }
  }
  return { ...common, items: data.items }
}
