import { formatBatchPrice } from '@/views/project/warehouse/warehouseBatchDisplay'

// 单价沿用批次八位精度，仅省略尾零；不参与金额计算或提交数据转换。
export const formatPurchasePrice = (value: string | null | undefined): string =>
  value === undefined ? '—' : formatBatchPrice(value).replace(/(\.\d*?[1-9])0+$|\.0+$/, '$1')
