import request from '@/config/axios'

export type ProjectOutsourcingOrderType = 'PROCESSING' | 'REPAIR'
export type ProjectOutsourcingOrderItemRole = 'INPUT' | 'OUTPUT'
export type ProjectOutsourcingSettlementBasis = 'FIXED' | 'PROCESSED_OUTPUT' | 'REPAIRED_RETURN'
export type ProjectOutsourcingOrderStatus =
  | 'DRAFT'
  | 'RELEASED'
  | 'IN_PROGRESS'
  | 'PARTIALLY_RECEIVED'
  | 'PENDING_RECONCILIATION'
  | 'RECONCILED'
  | 'CANCELLED'

export interface ProjectOutsourcingOrderPageReqVO extends PageParam {
  orderNo?: string
  projectId?: string
  planApprovalId?: string
  vendorId?: string
  orderType?: ProjectOutsourcingOrderType
  status?: ProjectOutsourcingOrderStatus
}

export interface ProjectOutsourcingOrderItemSaveReqVO {
  id?: string
  itemRole: ProjectOutsourcingOrderItemRole
  returnOfItemId?: string
  materialId?: string | null
  plannedQuantity: string
  settlementBasis: ProjectOutsourcingSettlementBasis
  taxIncludedUnitPrice: string
  taxRate: string
  remark?: string
}

export interface ProjectOutsourcingOrderSaveReqVO {
  id?: string
  orderNo: string
  projectId: string
  planApprovalId: string
  vendorId: string
  orderType: ProjectOutsourcingOrderType
  plannedStartDate?: string
  plannedEndDate?: string
  remark?: string
  items: ProjectOutsourcingOrderItemSaveReqVO[]
}

export interface ProjectOutsourcingOrderItemVO extends ProjectOutsourcingOrderItemSaveReqVO {
  id: string
  orderId: string
  materialCodeSnapshot?: string
  materialNameSnapshot?: string
  specModelSnapshot?: string
  unitSnapshot?: string
  cancelledQuantity: string
  settlementQuantity: string
  taxIncludedUnitPriceText?: string | null
  netUnitPrice?: string | null
}

export interface ProjectOutsourcingOrderVO extends Omit<
  ProjectOutsourcingOrderSaveReqVO,
  'id' | 'items'
> {
  productNameSnapshot?: string
  productQtySnapshot?: string
  productUnitSnapshot?: string
  projectName?: string
  id: string
  planName?: string
  planApprovalNo?: string
  vendorCodeSnapshot: string
  vendorNameSnapshot: string
  currency: string
  virtualFlow?: boolean
  status: ProjectOutsourcingOrderStatus
  releasedBy?: string
  releasedByName?: string
  releasedAt?: string
  reconciliationTime?: string
  cancelReason?: string
  items?: ProjectOutsourcingOrderItemVO[]
  createTime: string
  updateTime: string
}

export const ProjectOutsourcingOrderApi = {
  getProjectProduct: (projectId: string): Promise<{ productName?: string; productQty: string; productUnit?: string }> => request.get({ url: '/project/outsourcing/order/project-product', params: { projectId } }),

  getOrderPage: async (params: ProjectOutsourcingOrderPageReqVO) =>
    request.get<PageResult<ProjectOutsourcingOrderVO[]>>({
      url: '/project/outsourcing/order/page',
      params
    }),

  getOrder: async (id: string) =>
    request.get<ProjectOutsourcingOrderVO>({
      url: '/project/outsourcing/order/get',
      params: { id }
    }),

  createOrder: async (data: ProjectOutsourcingOrderSaveReqVO) =>
    request.post<string>({
      url: '/project/outsourcing/order/create',
      data,
      suppressBusinessError: true
    }),

  updateOrder: async (data: ProjectOutsourcingOrderSaveReqVO) =>
    request.put<boolean>({
      url: '/project/outsourcing/order/update',
      data,
      suppressBusinessError: true
    }),

  deleteOrder: async (id: string, reason: string, requestId: string) =>
    request.delete<boolean>({
      url: '/project/outsourcing/order/delete',
      params: { id },
      data: { reason, requestId }
    }),

  releaseOrder: async (id: string, reason: string, requestId: string) =>
    request.post<boolean>({
      url: '/project/outsourcing/order/release',
      params: { id },
      data: { reason, requestId }
    }),

  cancelOrder: async (id: string, reason: string, requestId: string) =>
    request.post<boolean>({
      url: '/project/outsourcing/order/cancel',
      params: { id },
      data: { reason, requestId }
    })
}
