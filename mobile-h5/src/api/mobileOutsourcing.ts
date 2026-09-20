import { request } from '@/utils/request'
interface PageParam {
  pageNo: number
  pageSize: number
}
interface PageResult<T> {
  list: T
  total: number
}

export interface ProjectOutsourcingVendorPageReqVO extends PageParam {
  vendorCode?: string
  name?: string
  status?: 'ACTIVE' | 'DISABLED'
}

export interface ProjectOutsourcingVendorSaveReqVO {
  id?: string
  vendorCode: string
  name: string
  contactName?: string
  contactPhone?: string
  taxNumber?: string
  defaultTaxRate?: string
  remark?: string
}

export interface ProjectOutsourcingVendorVO {
  id: string
  vendorCode: string
  vendorName: string
  status: 'ACTIVE' | 'DISABLED'
  contactName?: string
  contactPhone?: string
  taxNumber?: string
  defaultTaxRate?: string
  remark?: string
  createTime: string
  updateTime: string
}

export const ProjectOutsourcingVendorApi = {
  getVendorPage: async (params: ProjectOutsourcingVendorPageReqVO) =>
    request.get<PageResult<ProjectOutsourcingVendorVO[]>>({
      url: '/project/outsourcing/vendor/page',
      params,
    }),

  getVendor: async (id: string) =>
    request.get<ProjectOutsourcingVendorVO>({
      url: '/project/outsourcing/vendor/get',
      params: { id },
    }),

  createVendor: async (data: ProjectOutsourcingVendorSaveReqVO) =>
    request.post<string>({
      url: '/project/outsourcing/vendor/create',
      data,
    }),

  updateVendor: async (data: ProjectOutsourcingVendorSaveReqVO) =>
    request.put<boolean>({
      url: '/project/outsourcing/vendor/update',
      data,
    }),

  disableVendor: async (id: string, reason: string, requestId: string) =>
    request.post<boolean>({
      url: '/project/outsourcing/vendor/disable',
      params: { id },
      data: { reason, requestId },
    }),

  deleteVendor: async (id: string, reason: string, requestId: string) =>
    request.delete<boolean>({
      url: '/project/outsourcing/vendor/delete',
      params: { id },
      data: { reason, requestId },
    }),
}

export type ProjectOutsourcingOrderType = 'PROCESSING' | 'REPAIR'
export type ProjectOutsourcingOrderItemRole = 'INPUT' | 'OUTPUT'
export type ProjectOutsourcingSettlementBasis =
  | 'FIXED'
  | 'PROCESSED_OUTPUT'
  | 'REPAIRED_RETURN'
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
  materialId: string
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
}

export interface ProjectOutsourcingOrderVO extends Omit<
  ProjectOutsourcingOrderSaveReqVO,
  'id' | 'items'
> {
  projectName?: string
  id: string
  planName?: string
  planApprovalNo?: string
  vendorCodeSnapshot: string
  vendorNameSnapshot: string
  currency: string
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
  getOrderPage: async (params: ProjectOutsourcingOrderPageReqVO) =>
    request.get<PageResult<ProjectOutsourcingOrderVO[]>>({
      url: '/project/outsourcing/order/page',
      params,
    }),

  getOrder: async (id: string) =>
    request.get<ProjectOutsourcingOrderVO>({
      url: '/project/outsourcing/order/get',
      params: { id },
    }),

  createOrder: async (data: ProjectOutsourcingOrderSaveReqVO) =>
    request.post<string>({
      url: '/project/outsourcing/order/create',
      data,
    }),

  updateOrder: async (data: ProjectOutsourcingOrderSaveReqVO) =>
    request.put<boolean>({
      url: '/project/outsourcing/order/update',
      data,
    }),

  deleteOrder: async (id: string, reason: string, requestId: string) =>
    request.delete<boolean>({
      url: '/project/outsourcing/order/delete',
      params: { id },
      data: { reason, requestId },
    }),

  releaseOrder: async (id: string, reason: string, requestId: string) =>
    request.post<boolean>({
      url: '/project/outsourcing/order/release',
      params: { id },
      data: { reason, requestId },
    }),

  cancelOrder: async (id: string, reason: string, requestId: string) =>
    request.post<boolean>({
      url: '/project/outsourcing/order/cancel',
      params: { id },
      data: { reason, requestId },
    }),
}

export type ProjectOutsourcingDocumentStatus =
  | 'DRAFT'
  | 'CONFIRMED'
  | 'REVERSED'

export interface ProjectOutsourcingIssueItemReqVO {
  orderItemId: string
  quantity: string
  sourceWarehouseCode: string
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
  materialId: string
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
  projectName?: string
  id: string
  issueNo: string
  orderId: string
  projectId: string
  orderNo?: string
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
  getIssuePage: async (params: ProjectOutsourcingIssuePageReqVO) => {
    return await request.get<PageResult<ProjectOutsourcingIssueVO[]>>({
      url: '/project/outsourcing/issue/page',
      params,
    })
  },

  getIssue: async (id: string) => {
    return await request.get<ProjectOutsourcingIssueVO>({
      url: '/project/outsourcing/issue/get',
      params: { id },
    })
  },

  createIssue: async (data: ProjectOutsourcingIssueCreateReqVO) => {
    return await request.post<string>({
      url: '/project/outsourcing/issue/create',
      data,
    })
  },

  updateIssue: async (data: ProjectOutsourcingIssueUpdateReqVO) => {
    return await request.put<boolean>({
      url: '/project/outsourcing/issue/update',
      data,
    })
  },

  deleteIssue: async (id: string, reason: string, requestId: string) => {
    return await request.delete<boolean>({
      url: '/project/outsourcing/issue/delete',
      params: { id },
      data: { reason, requestId },
    })
  },

  confirmIssue: async (id: string, reason: string, requestId: string) => {
    return await request.post<boolean>({
      url: '/project/outsourcing/issue/confirm',
      params: { id },
      data: { reason, requestId },
    })
  },

  reverseIssue: async (id: string, reason: string, requestId: string) => {
    return await request.post<boolean>({
      url: '/project/outsourcing/issue/reverse',
      params: { id },
      data: { reason, requestId },
    })
  },
}

export type ProjectOutsourcingReceiptStatus = 'DRAFT' | 'CONFIRMED' | 'REVERSED'
export type ProjectOutsourcingReceiptItemType =
  | 'PROCESSED_OUTPUT'
  | 'INPUT_CONSUMPTION'
  | 'UNUSED_INPUT_RETURN'
  | 'REPAIRED_RETURN'

export interface ProjectOutsourcingReceiptConsumptionMappingReqVO {
  issueItemId: string
  quantity: string
}

export interface ProjectOutsourcingReceiptItemReqVO {
  orderItemId: string
  itemType: ProjectOutsourcingReceiptItemType
  quantity: string
  targetWarehouseCode?: string
  consumptions?: ProjectOutsourcingReceiptConsumptionMappingReqVO[]
}

export interface ProjectOutsourcingReceiptCreateReqVO {
  receiptNo: string
  orderId: string
  requestId: string
  remark: string
  items: ProjectOutsourcingReceiptItemReqVO[]
}

export interface ProjectOutsourcingReceiptUpdateReqVO {
  id: string
  requestId: string
  remark: string
  items: ProjectOutsourcingReceiptItemReqVO[]
}

export interface ProjectOutsourcingReceiptPageReqVO extends PageParam {
  receiptNo?: string
  orderId?: string
  projectId?: string
  status?: ProjectOutsourcingReceiptStatus
}

export interface ProjectOutsourcingReceiptConsumptionMappingVO {
  id?: string
  receiptId?: string
  outputReceiptItemId?: string
  sortNo?: number
  sourceIssueItemId: string
  quantity: string
}

export interface ProjectOutsourcingOutputCostAllocationVO {
  id?: string
  outputReceiptItemId?: string
  consumptionAllocationId?: string
  allocatedInputQuantity?: string
  allocatedInputCost?: string
  outputQuantity?: string
  serviceGrossAmount?: string
  serviceNetAmount?: string
  serviceTaxAmount?: string
  outputUnitCost?: string
  roundingRemainder?: string
}

export interface ProjectOutsourcingReceiptItemVO extends ProjectOutsourcingReceiptItemReqVO {
  id: string
  receiptId: string
  materialId: string
  materialCodeSnapshot?: string
  materialNameSnapshot?: string
  specModelSnapshot?: string
  unitSnapshot?: string
  sourceWarehouseCode?: string
  sourceWarehouseName?: string
  targetWarehouseName?: string
  sourceStockLedgerId?: string
  targetStockLedgerId?: string
}

export interface ProjectOutsourcingReceiptVO {
  projectName?: string
  id: string
  receiptNo: string
  orderId: string
  projectId: string
  orderNo?: string
  planApprovalId?: string
  planApprovalNo?: string
  vendorId?: string
  vendorCodeSnapshot?: string
  vendorNameSnapshot?: string
  orderType?: string
  currency?: string
  status: ProjectOutsourcingReceiptStatus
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
  items?: ProjectOutsourcingReceiptItemVO[]
  consumptionMappings?: ProjectOutsourcingReceiptConsumptionMappingVO[]
  outputCostAllocations?: ProjectOutsourcingOutputCostAllocationVO[]
  createTime: string
  updateTime?: string
}

export const ProjectOutsourcingReceiptApi = {
  getReceiptPage: async (params: ProjectOutsourcingReceiptPageReqVO) => {
    return await request.get<PageResult<ProjectOutsourcingReceiptVO[]>>({
      url: '/project/outsourcing/receipt/page',
      params,
    })
  },

  getReceipt: async (id: string) => {
    return await request.get<ProjectOutsourcingReceiptVO>({
      url: '/project/outsourcing/receipt/get',
      params: { id },
    })
  },

  createReceipt: async (data: ProjectOutsourcingReceiptCreateReqVO) => {
    return await request.post<string>({
      url: '/project/outsourcing/receipt/create',
      data,
    })
  },

  updateReceipt: async (data: ProjectOutsourcingReceiptUpdateReqVO) => {
    return await request.put<boolean>({
      url: '/project/outsourcing/receipt/update',
      data,
    })
  },

  deleteReceipt: async (id: string, reason: string, requestId: string) => {
    return await request.delete<boolean>({
      url: '/project/outsourcing/receipt/delete',
      params: { id },
      data: { reason, requestId },
    })
  },

  confirmReceipt: async (id: string, reason: string, requestId: string) => {
    return await request.post<boolean>({
      url: '/project/outsourcing/receipt/confirm',
      params: { id },
      data: { reason, requestId },
    })
  },

  reverseReceipt: async (id: string, reason: string, requestId: string) => {
    return await request.post<boolean>({
      url: '/project/outsourcing/receipt/reverse',
      params: { id },
      data: { reason, requestId },
    })
  },
}

export type ProjectOutsourcingLossResponsibility = 'COMPANY' | 'VENDOR'

export interface ProjectOutsourcingReconciliationLossReqVO {
  orderItemId: string
  quantity: string
  responsibility: ProjectOutsourcingLossResponsibility
  reason: string
}

export interface ProjectOutsourcingReconciliationChargeReqVO {
  chargeType: 'SERVICE_FEE' | 'LOSS_DEDUCTION' | 'OTHER_ADJUSTMENT'
  orderItemId?: string
  lossId?: string
  settlementBasis?: 'FIXED' | 'PROCESSED_OUTPUT' | 'REPAIRED_RETURN'
  quantity?: string
  taxIncludedUnitPrice?: string
  taxRate?: string
  grossAmount: string
  netAmount: string
  taxAmount: string
  remark?: string
}

export interface ProjectOutsourcingReconciliationCreateReqVO {
  reconciliationNo: string
  orderId: string
  requestId: string
  remark: string
  losses?: ProjectOutsourcingReconciliationLossReqVO[]
  adjustmentAmount?: string
  adjustmentReason?: string
}

export interface ProjectOutsourcingReconciliationUpdateReqVO {
  id: string
  requestId: string
  remark?: string
  losses?: ProjectOutsourcingReconciliationLossReqVO[]
  adjustmentAmount?: string
  adjustmentReason?: string
}

export interface ProjectOutsourcingReconciliationPageReqVO extends PageParam {
  reconciliationNo?: string
  orderId?: string
  projectId?: string
  status?: ProjectOutsourcingDocumentStatus
}

export interface ProjectOutsourcingReconciliationChargeVO extends ProjectOutsourcingReconciliationChargeReqVO {
  id: string
  reconciliationId: string
}

export interface ProjectOutsourcingReconciliationLossVO extends ProjectOutsourcingReconciliationLossReqVO {
  id: string
  reconciliationId: string
  unitCost: string
  amount: string
  sourceStockLedgerId?: string
  reverseSourceId?: string
}

export interface ProjectOutsourcingReconciliationCancelSnapshotVO {
  id: string
  reconciliationId: string
  orderItemId: string
  cancelledQuantityBefore: string
  cancelledQuantityDelta: string
}

export interface ProjectOutsourcingOperationLogVO {
  id: string
  actionType?: string
  actionName: string
  operatorUserId: string
  operatorUserName?: string
  reason?: string
  operateTime: string
}

export interface ProjectOutsourcingInputQuantityFactVO {
  orderItemId: string
  netIssuedQuantity: string
  netConsumedQuantity: string
  netUnusedReturnQuantity: string
  netRepairedReturnQuantity: string
  companyLossQuantity: string
  vendorLossQuantity: string
}

export interface ProjectOutsourcingLossAllocationVO {
  id: string
  lossId: string
  sourceIssueItemId: string
  sourceStockLedgerId: string
  quantity: string
  unitCost: string
  amount: string
}

export interface ProjectOutsourcingStockLedgerVO {
  id: string
  direction: string
  changeQty: string
  unitPrice: string
  amount: string
  reverseSourceId?: string
}

export interface ProjectOutsourcingCostLedgerVO {
  id: string
  costType: string
  amount: string
  reverseFlag: boolean
  reverseSourceId?: string
}

export interface ProjectOutsourcingReconciliationVO {
  projectName?: string
  id: string
  reconciliationNo: string
  orderId: string
  projectId: string
  orderNo?: string
  status: ProjectOutsourcingDocumentStatus
  activeSlot?: number
  serviceGrossAmount: string
  serviceNetAmount: string
  serviceTaxAmount: string
  companyLossCost: string
  vendorLossDeduction: string
  adjustmentAmount: string
  payableAmount: string
  requestId: string
  confirmedBy?: string
  confirmedByName?: string
  confirmedAt?: string
  reverseRequestId?: string
  reversedBy?: string
  reversedByName?: string
  reversedAt?: string
  reverseReason?: string
  remark?: string
  charges?: ProjectOutsourcingReconciliationChargeVO[]
  losses?: ProjectOutsourcingReconciliationLossVO[]
  cancelSnapshots?: ProjectOutsourcingReconciliationCancelSnapshotVO[]
  inputQuantityFacts?: ProjectOutsourcingInputQuantityFactVO[]
  lossAllocations?: ProjectOutsourcingLossAllocationVO[]
  stockLedgers?: ProjectOutsourcingStockLedgerVO[]
  costLedgers?: ProjectOutsourcingCostLedgerVO[]
  operationLogs?: ProjectOutsourcingOperationLogVO[]
  orderType?: 'PROCESSING' | 'REPAIR'
  createTime: string
  updateTime: string
}

export const ProjectOutsourcingReconciliationApi = {
  getReconciliationPage: async (
    params: ProjectOutsourcingReconciliationPageReqVO,
  ) => {
    return await request.get<PageResult<ProjectOutsourcingReconciliationVO[]>>({
      url: '/project/outsourcing/reconciliation/page',
      params,
    })
  },

  getReconciliation: async (id: string) => {
    return await request.get<ProjectOutsourcingReconciliationVO>({
      url: '/project/outsourcing/reconciliation/get',
      params: { id },
    })
  },

  createReconciliation: async (
    data: ProjectOutsourcingReconciliationCreateReqVO,
  ) => {
    return await request.post<string>({
      url: '/project/outsourcing/reconciliation/create',
      data,
    })
  },

  updateReconciliation: async (
    data: ProjectOutsourcingReconciliationUpdateReqVO,
  ) => {
    return await request.put<boolean>({
      url: '/project/outsourcing/reconciliation/update',
      data,
    })
  },

  deleteReconciliation: async (
    id: string,
    reason: string,
    requestId: string,
  ) => {
    return await request.delete<boolean>({
      url: '/project/outsourcing/reconciliation/delete',
      params: { id },
      data: { reason, requestId },
    })
  },

  confirmReconciliation: async (
    id: string,
    reason: string,
    requestId: string,
  ) => {
    return await request.post<boolean>({
      url: '/project/outsourcing/reconciliation/confirm',
      params: { id },
      data: { reason, requestId },
    })
  },

  reverseReconciliation: async (
    id: string,
    reason: string,
    requestId: string,
  ) => {
    return await request.post<boolean>({
      url: '/project/outsourcing/reconciliation/reverse',
      params: { id },
      data: { reason, requestId },
    })
  },
}
