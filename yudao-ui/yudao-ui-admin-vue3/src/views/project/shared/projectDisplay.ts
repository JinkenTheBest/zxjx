export const projectStatusOptions = [
  { label: '已开单', value: 'opened' },
  { label: '技术准备中', value: 'technical_preparing' },
  { label: '技术已确认', value: 'technical_confirmed' },
  { label: '待分派', value: 'pending_dispatch' },
  { label: '已分派', value: 'dispatched' },
  { label: '生产中', value: 'producing' },
  { label: '待验收', value: 'pending_acceptance' },
  { label: '返修中', value: 'reworking' },
  { label: '待入库', value: 'pending_inbound' },
  { label: '部分入库', value: 'partial_inbound' },
  { label: '待发货', value: 'pending_outbound' },
  { label: '部分发货', value: 'partial_outbound' },
  { label: '已发货', value: 'delivered' },
  { label: '售后/质保中', value: 'warranty' },
  { label: '已完成', value: 'completed' },
  { label: '已取消', value: 'cancelled' },
  { label: '已作废', value: 'voided' }
]

export const getProjectStatusLabel = (status: string) =>
  projectStatusOptions.find((option) => option.value === status)?.label ?? (status ? '未知状态' : '—')

export const getProjectTypeLabel = (projectType?: string) =>
  projectType === 'REPAIR' ? '维修' : projectType === 'PROCESS' ? '制作' : projectType ? '未知类型' : '—'
