import request from '@/config/axios'

export interface ProjectStockLedgerPageReqVO extends PageParam {
  warehouseId?: string
  ledgerId?: string
  materialId?: string
  projectId?: string
  bizType?: string
  bizId?: string
  createTime?: [string, string]
}

export interface ProjectStockLedgerVO {
  warehouseCode?: string | null
  warehouseName?: string | null
  quantityScope?: 'material' | 'warehouse' | null
  totalBeforeQty?: string | number | null
  totalAfterQty?: string | number | null
  totalBeforeAvailableQty?: string | number | null
  totalAfterAvailableQty?: string | number | null
  scopeChanges?: string | null
  creator?: string | null
  operatorName?: string | null
  beforeAvailableQty?: string | number | null
  afterAvailableQty?: string | number | null
  projectName?: string
  materialName?: string
  bizNo?: string
  bizDescription?: string
  id: string | number
  materialId: string | number
  projectId?: string | number | null
  bizType: string
  bizId: string | number
  changeQty: string | number
  beforeQty: string | number
  afterQty: string | number
  unitPrice?: string | number | null
  amount?: string | number | null
  taxRate?: string | null
  netUnitPrice?: string | null
  netAmount?: string | null
  reverseFlag: boolean
  reverseSourceId?: string | number | null
  createTime: string
}

export const ProjectStockLedgerApi = {
  getStockLedgerPage: async (params: ProjectStockLedgerPageReqVO) => {
    return await request.get<PageResult<ProjectStockLedgerVO[]>>({
      url: '/project/stock-ledger/page',
      params
    })
  }
}
