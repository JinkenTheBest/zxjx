import request from '@/config/axios'

export type ProjectOutsourcingReceiptStatus = 'DRAFT' | 'CONFIRMED' | 'REVERSED'
export type ProjectOutsourcingReceiptItemType =
  | 'PROCESSED_OUTPUT'
  | 'INPUT_CONSUMPTION'
  | 'UNUSED_INPUT_RETURN'
  | 'REPAIRED_RETURN'

export interface ProjectOutsourcingReceiptConsumptionMappingReqVO {
  issueItemId?: string
  orderItemId?: string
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
  sourceIssueItemId?: string
  sourceOrderItemId?: string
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
  materialId?: string | null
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
  productNameSnapshot?: string | null
  productQtySnapshot?: string | null
  productUnitSnapshot?: string | null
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
  virtualFlow?: boolean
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
      params
    })
  },

  getReceipt: async (id: string) => {
    return await request.get<ProjectOutsourcingReceiptVO>({
      url: '/project/outsourcing/receipt/get',
      params: { id }
    })
  },

  createReceipt: async (data: ProjectOutsourcingReceiptCreateReqVO) => {
    return await request.post<string>({ url: '/project/outsourcing/receipt/create', data })
  },

  updateReceipt: async (data: ProjectOutsourcingReceiptUpdateReqVO) => {
    return await request.put<boolean>({ url: '/project/outsourcing/receipt/update', data })
  },

  deleteReceipt: async (id: string, reason: string, requestId: string) => {
    return await request.delete<boolean>({
      url: '/project/outsourcing/receipt/delete',
      params: { id },
      data: { reason, requestId }
    })
  },

  confirmReceipt: async (id: string, reason: string, requestId: string) => {
    return await request.post<boolean>({
      url: '/project/outsourcing/receipt/confirm',
      params: { id },
      data: { reason, requestId }
    })
  },

  reverseReceipt: async (id: string, reason: string, requestId: string) => {
    return await request.post<boolean>({
      url: '/project/outsourcing/receipt/reverse',
      params: { id },
      data: { reason, requestId }
    })
  }
}
