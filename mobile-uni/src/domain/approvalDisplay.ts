import type { ApprovalTaskDetail } from '@/api/applications'

const statusLabels: Record<number, string> = {
  [-2]: '已跳过', [-1]: '未开始（预计）', 0: '待审批', 1: '审批中',
  2: '已通过', 3: '已拒绝', 4: '已取消', 5: '已退回', 7: '通过中'
}

export const approvalStatusLabel = (status?: number): string =>
  status == null ? '状态未提供' : statusLabels[status] || '未知状态'

// BPM可能为旧任务返回同一用户的后续待办；只能办理本次打开的任务。
export const canHandleApproval = (detail: ApprovalTaskDetail | undefined, taskId: string, readonly: boolean): boolean => {
  const approval = detail?.approvalDetail
  const task = approval?.todoTask
  return !readonly && !!taskId && approval?.status === 1 && task?.id === taskId
    && task.status === 1 && !task.endTime
}
