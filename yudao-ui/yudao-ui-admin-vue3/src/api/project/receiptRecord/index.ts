import request from '@/config/axios'

export interface ReceiptRecordSaveReqVO {
  id?: string
  receiptNo: string
  projectId: string
  receiptAmount: string
  receiptDate: string
  payerName?: string
  remark?: string
  customData?: Record<string, unknown>
}

export interface ReceiptRecordVO extends ReceiptRecordSaveReqVO {
  id: string
  projectName?: string
  projectCode?: string
  approvalStatus: string
  processInstanceId?: string
  createTime?: string
}

export interface ReceiptRecordPageReqVO extends PageParam {
  receiptNo?: string
  projectId?: string
  receiptDate?: string[]
  payerName?: string
  approvalStatus?: string
}

const receiptStatusLabels: Record<string, string> = {
  draft: '草稿', approved: '已确认', approving: '审批中', rejected: '已驳回', cancelled: '已取消'
}
export const receiptStatusLabel = (status?: string) => receiptStatusLabels[status || ''] || '未知状态'

export const ReceiptRecordApi = {
  getPage: (params: ReceiptRecordPageReqVO) =>
    request.get<{ list: ReceiptRecordVO[]; total: number }>({ url: '/project/receipt-record/page', params }),
  get: (id: string) => request.get<ReceiptRecordVO>({ url: '/project/receipt-record/get', params: { id } }),
  create: (data: ReceiptRecordSaveReqVO) => request.post({ url: '/project/receipt-record/create', data }),
  update: (data: ReceiptRecordSaveReqVO) => request.put({ url: '/project/receipt-record/update', data }),
  confirm: (id: string) => request.post({ url: '/project/receipt-record/confirm', params: { id } }),
  delete: (id: string, reason: string) => request.delete({ url: '/project/receipt-record/delete', params: { id, reason } })
}
