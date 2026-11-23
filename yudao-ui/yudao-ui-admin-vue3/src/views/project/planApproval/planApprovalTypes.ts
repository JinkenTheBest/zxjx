const planApprovalTypeLabels: Record<string, string> = {
  purchase: '采购',
  expense: '费用',
  material: '领料',
  outsourcing: '外协'
}

export const planApprovalTypeOptions = Object.entries(planApprovalTypeLabels).map(([value, label]) => ({
  value,
  label
}))

export const normalizePlanApprovalType = (value: string) => {
  const type = value.trim()
  if (type.toLowerCase() === 'purchase') return 'purchase'
  return planApprovalTypeOptions.find((option) => option.label === type)?.value || type
}

export const getPlanApprovalTypeLabel = (value?: string) =>
  (value && planApprovalTypeLabels[value]) || value || '-'

export const statusOptions = [
  { label: '草稿', value: 'draft', type: 'info' },
  { label: '已提交', value: 'submitted', type: 'primary' },
  { label: '审批中', value: 'processing', type: 'warning' },
  { label: '已通过', value: 'approved', type: 'success' },
  { label: '已确认', value: 'confirmed', type: 'success' },
  { label: '已驳回', value: 'rejected', type: 'danger' },
  { label: '已撤回', value: 'withdrawn', type: 'info' },
  { label: '已取消', value: 'canceled', type: 'info' },
  { label: '已废弃', value: 'superseded', type: 'info' },
  { label: '已作废', value: 'voided', type: 'danger' }
] as const

export const getStatusMeta = (status: string) =>
  statusOptions.find((item) => item.value === status) ?? { label: '未知状态', type: 'info' as const }
