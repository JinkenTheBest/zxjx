const statuses: Record<string, string> = {
  draft:'草稿', pending:'待开始', submitted:'待审批', approving:'审批中', approved:'已通过', rejected:'已拒绝', returned:'已退回', withdrawn:'已撤回', canceled:'已取消', cancelled:'已取消', voided:'已作废', active:'有效', disabled:'已停用', enabled:'已启用', pending_approval:'待审批', in_progress:'进行中', paused:'已暂停', finished:'已完成', completed:'已完成', confirmed:'已确认', reversed:'已冲销', released:'已发布', processing:'处理中', qualified:'合格', unqualified:'不合格', mixed:'部分合格', pending_rectification:'待整改', rectifying:'整改中', pending_recheck:'待复验', recheck_qualified:'复验合格', recheck_unqualified:'复验不合格', partially_received:'部分返回', pending_reconciliation:'待对账', reconciled:'已对账', wait_inbound:'待入库', rework_pending:'待返工'
}
const types: Record<string, string> = {
  purchase:'采购', expense:'费用', material:'领料', outsourcing:'外协', cost_apply:'费用申请', material_requisition:'领料申请', plan_approval:'计划申请', stock_cost_adjustment:'成本调整', inbound_reversal:'入库冲销', repair:'维修', process:'制作', company:'公司', project:'项目'
}
export const businessStatusLabel = (value?: string, pendingLabel = '待开始'): string => {
  const text = value?.trim() || ''
  if (text.toLowerCase() === 'pending') return pendingLabel
  if (text.toLowerCase() === 'superseded') return '已替代'
  return statuses[text.toLowerCase()] || (/[^\x00-\x7F]/.test(text) ? text : '状态待核对')
}
export const businessTypeLabel = (value?: string, fallback = '未填写'): string => {
  const text = value?.trim() || ''
  return types[text.toLowerCase()] || text || fallback
}
export const businessStatusTone = (value?: string): 'success' | 'warning' | 'danger' | 'neutral' => {
  const status = value?.toLowerCase() || ''
  if (['approved','confirmed','completed','finished','qualified','active'].includes(status)) return 'success'
  if (['submitted','approving','pending_approval','in_progress','processing','pending_recheck'].includes(status)) return 'warning'
  if (['rejected','unqualified','recheck_unqualified'].includes(status)) return 'danger'
  return 'neutral'
}
