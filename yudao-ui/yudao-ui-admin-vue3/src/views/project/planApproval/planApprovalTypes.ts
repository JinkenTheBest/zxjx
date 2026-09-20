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
  return planApprovalTypeOptions.find((option) => option.label === type)?.value || type
}

export const getPlanApprovalTypeLabel = (value?: string) =>
  (value && planApprovalTypeLabels[value]) || value || '-'
