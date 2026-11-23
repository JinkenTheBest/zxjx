import request from '@/config/axios'
import type { ProjectOutsourcingOrderStatus } from './order'
import type { ProjectOutsourcingReceiptItemType, ProjectOutsourcingReceiptStatus } from './receipt'

export type ProjectOutsourcingDocumentStatus = 'DRAFT' | 'CONFIRMED' | 'REVERSED'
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
  finalPayableAmount: string
  finalTaxRate?: string
  losses?: ProjectOutsourcingReconciliationLossReqVO[]
}

export interface ProjectOutsourcingReconciliationUpdateReqVO {
  id: string
  requestId: string
  remark?: string
  finalPayableAmount?: string
  finalTaxRate?: string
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

export interface ProjectOutsourcingReconciliationOrderOptionVO {
  id: string
  orderNo: string
  projectId: string
  projectName?: string
  status: ProjectOutsourcingOrderStatus
}

export interface ProjectOutsourcingReconciliationOrderOptionsReqVO extends PageParam {
  projectId: string
  orderNo?: string
}

export interface ProjectOutsourcingReconciliationReceiptTraceVO {
  id: string
  receiptNo: string
  status: ProjectOutsourcingReceiptStatus
  remark?: string | null
  createTime?: string | null
  confirmedAt?: string | null
  reversedAt?: string | null
  items: {
    id: string
    orderItemId: string
    itemType: ProjectOutsourcingReceiptItemType
    quantity: string
    unitSnapshot?: string | null
  }[]
}

export interface ProjectOutsourcingReconciliationOrderContextVO {
  order: ProjectOutsourcingReconciliationOrderOptionVO & {
    vendorNameSnapshot?: string | null
    productNameSnapshot?: string | null
    productQtySnapshot?: string | null
    productUnitSnapshot?: string | null
    plannedStartDate?: string | null
    plannedEndDate?: string | null
  }
  receipts: ProjectOutsourcingReconciliationReceiptTraceVO[] | null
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
  productNameSnapshot?: string | null
  productQtySnapshot?: string | null
  productUnitSnapshot?: string | null
  projectName?: string
  id: string
  reconciliationNo: string
  orderId: string
  projectId: string
  orderNo?: string
  virtualFlow?: boolean
  status: ProjectOutsourcingDocumentStatus
  activeSlot?: number
  serviceGrossAmount: string
  serviceNetAmount: string
  serviceTaxAmount: string
  companyLossCost: string
  vendorLossDeduction: string
  adjustmentAmount: string
  payableAmount: string
  finalPayableAmount: string | null
  finalTaxRate?: string | null
  finalNetPayableAmount?: string | null
  effectivePayableAmount?: string | null
  receiptSnapshots?: ProjectOutsourcingReconciliationReceiptTraceVO[] | null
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

export interface ProjectOutsourcingReconciliationPreviewVO {
  reconciliationId: string
  serviceGrossAmount: string
  serviceNetAmount: string
  serviceTaxAmount: string
  companyLossCost: string
  vendorLossDeduction: string
  adjustmentAmount: string
  payableAmount: string
  finalPayableAmount: string | null
  finalTaxRate?: string | null
  finalNetPayableAmount?: string | null
  effectivePayableAmount?: string | null
  charges: ProjectOutsourcingReconciliationChargeReqVO[]
}

export const ProjectOutsourcingReconciliationApi = {
  getOrderOptions: (params: ProjectOutsourcingReconciliationOrderOptionsReqVO) =>
    request.get<PageResult<ProjectOutsourcingReconciliationOrderOptionVO[]>>({
      url: '/project/outsourcing/reconciliation/order-options',
      params,
      suppressBusinessError: true
    }),

  getOrderContext: (orderId: string) =>
    request.get<ProjectOutsourcingReconciliationOrderContextVO>({
      url: '/project/outsourcing/reconciliation/order-context',
      params: { orderId },
      suppressBusinessError: true
    }),

  previewReconciliation: async (id: string) => {
    return await request.get<ProjectOutsourcingReconciliationPreviewVO>({
      url: '/project/outsourcing/reconciliation/preview',
      params: { id },
      suppressBusinessError: true
    })
  },

  getReconciliationPage: async (params: ProjectOutsourcingReconciliationPageReqVO) => {
    return await request.get<PageResult<ProjectOutsourcingReconciliationVO[]>>({
      url: '/project/outsourcing/reconciliation/page',
      params
    })
  },

  getReconciliation: async (id: string, suppressBusinessError = false) => {
    return await request.get<ProjectOutsourcingReconciliationVO>({
      url: '/project/outsourcing/reconciliation/get',
      params: { id },
      suppressBusinessError
    })
  },

  createReconciliation: async (data: ProjectOutsourcingReconciliationCreateReqVO) => {
    return await request.post<string>({
      url: '/project/outsourcing/reconciliation/create',
      data,
      suppressBusinessError: true
    })
  },

  updateReconciliation: async (data: ProjectOutsourcingReconciliationUpdateReqVO) => {
    return await request.put<boolean>({
      url: '/project/outsourcing/reconciliation/update',
      data,
      suppressBusinessError: true
    })
  },

  deleteReconciliation: async (id: string, reason: string, requestId: string) => {
    return await request.delete<boolean>({
      url: '/project/outsourcing/reconciliation/delete',
      params: { id },
      data: { reason, requestId }
    })
  },

  confirmReconciliation: async (id: string, reason: string, requestId: string) => {
    return await request.post<boolean>({
      url: '/project/outsourcing/reconciliation/confirm',
      params: { id },
      data: { reason, requestId },
      suppressBusinessError: true
    })
  },

  reverseReconciliation: async (id: string, reason: string, requestId: string) => {
    return await request.post<boolean>({
      url: '/project/outsourcing/reconciliation/reverse',
      params: { id },
      data: { reason, requestId }
    })
  }
}
