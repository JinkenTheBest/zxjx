import request from '@/config/axios'

export type ProjectOutsourcingDocumentStatus = 'DRAFT' | 'CONFIRMED' | 'REVERSED'

export interface ProjectOutsourcingIssueItemReqVO {
  orderItemId: string
  quantity: string
  sourceWarehouseCode?: string
}

export interface ProjectOutsourcingIssueCreateReqVO {
  issueNo: string
  orderId: string
  requestId: string
  remark: string
  items: ProjectOutsourcingIssueItemReqVO[]
}

export interface ProjectOutsourcingIssueUpdateReqVO {
  id: string
  requestId: string
  remark?: string
  items: ProjectOutsourcingIssueItemReqVO[]
}

export interface ProjectOutsourcingIssuePageReqVO extends PageParam {
  issueNo?: string
  orderId?: string
  projectId?: string
  status?: ProjectOutsourcingDocumentStatus
}

export interface ProjectOutsourcingIssueItemVO extends ProjectOutsourcingIssueItemReqVO {
  id: string
  issueId: string
  quantityText?: string
  materialId?: string | null
  materialCodeSnapshot?: string
  materialNameSnapshot?: string
  specModelSnapshot?: string
  unitSnapshot?: string
  inventoryUnitCost?: string
  sourceWarehouseName?: string
  targetWarehouseCode?: string
  targetWarehouseName?: string
  sourceStockLedgerId?: string
  targetStockLedgerId?: string
  plannedQuantity?: string
  cancelledQuantity?: string
  confirmedNetQuantity?: string
  remainingIssueQuantity?: string
}

export interface ProjectOutsourcingIssueVO {
  productNameSnapshot?: string | null
  productQtySnapshot?: string | null
  productUnitSnapshot?: string | null
  projectName?: string
  id: string
  issueNo: string
  orderId: string
  projectId: string
  orderNo?: string
  virtualFlow?: boolean
  status: ProjectOutsourcingDocumentStatus
  requestId: string
  confirmedBy?: string
  confirmedByName?: string
  confirmedAt?: string
  confirmReason?: string | null
  reverseRequestId?: string
  reversedBy?: string
  reversedByName?: string
  reversedAt?: string
  reverseReason?: string
  remark?: string
  items?: ProjectOutsourcingIssueItemVO[]
  createTime: string
  updateTime?: string
}

export const ProjectOutsourcingIssueApi = {
  getFractionalOrderItemIds: (orderId: string) =>
    request.get<string[]>({
      url: '/project/outsourcing/issue/fractional-order-items',
      params: { orderId },
      suppressBusinessError: true
    }),

  getIssuePage: async (params: ProjectOutsourcingIssuePageReqVO) => {
    return await request.get<PageResult<ProjectOutsourcingIssueVO[]>>({
      url: '/project/outsourcing/issue/page',
      params
    })
  },

  getIssue: async (id: string) => {
    return await request.get<ProjectOutsourcingIssueVO>({
      url: '/project/outsourcing/issue/get',
      params: { id }
    })
  },

  createIssue: async (data: ProjectOutsourcingIssueCreateReqVO) => {
    return await request.post<string>({ url: '/project/outsourcing/issue/create', data })
  },

  updateIssue: async (data: ProjectOutsourcingIssueUpdateReqVO) => {
    return await request.put<boolean>({ url: '/project/outsourcing/issue/update', data })
  },

  deleteIssue: async (id: string, reason: string, requestId: string) => {
    return await request.delete<boolean>({
      url: '/project/outsourcing/issue/delete',
      params: { id },
      data: { reason, requestId }
    })
  },

  confirmIssue: async (id: string, reason: string, requestId: string) => {
    return await request.post<boolean>({
      url: '/project/outsourcing/issue/confirm',
      suppressBusinessError: true,
      params: { id },
      data: { reason, requestId }
    })
  },

  reverseIssue: async (id: string, reason: string, requestId: string) => {
    return await request.post<boolean>({
      url: '/project/outsourcing/issue/reverse',
      params: { id },
      data: { reason, requestId }
    })
  }
}
