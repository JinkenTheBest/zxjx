import { toScaledQuantity } from '@/views/project/shared/quantity.mjs'
import { warehouseError } from './warehouseError'

const invalidDecimal = (field: string): never => {
  throw new Error(`库存批次查询失败：${field}格式异常`)
}

const scaledDecimal = (value: string, integers: number, scale: number, field: string): bigint => {
  if (typeof value !== 'string' || !/^\d+(?:\.\d+)?$/.test(value)) return invalidDecimal(field)
  const [whole, fraction = ''] = value.split('.')
  const integer = whole.replace(/^0+(?=\d)/, '')
  if (integer.length > integers || fraction.length > scale) return invalidDecimal(field)
  return BigInt(integer + fraction.padEnd(scale, '0'))
}

export const formatBatchQuantity = (value: string): string => {
  if (typeof value !== 'string' || !/^\d+(?:\.\d+)?$/.test(value)) return invalidDecimal('数量')
  let quantity: bigint
  try { quantity = toScaledQuantity(value) }
  catch { return invalidDecimal('数量') }
  const fraction = String(quantity % 10000n).padStart(4, '0').replace(/0+$/, '')
  return `${quantity / 10000n}${fraction ? `.${fraction}` : ''}`
}

export const formatBatchPrice = (value: string | null): string => {
  if (value === null) return '未定价'
  const price = scaledDecimal(value, 16, 8, '单价')
  return `${price / 100000000n}.${String(price % 100000000n).padStart(8, '0')}`
}

export const formatBatchAmount = (value: string | null): string => {
  if (value === null) return '未计价'
  const cents = (scaledDecimal(value, 30, 12, '金额') + 5000000000n) / 10000000000n
  return `${cents / 100n}.${String(cents % 100n).padStart(2, '0')}`
}

export const batchError = (node: string, cause: unknown): string => {
  const message = typeof cause === 'string' ? cause : cause instanceof Error ? cause.message : ''
  const localReason = /^库存批次查询失败：(批次查询参数无效|返回批次数据格式异常|返回批次范围不一致|数量格式异常|单价格式异常|金额格式异常)$/.exec(message)?.[1]
  const serviceReason = [
    '编号必须为有效正整数', '分页参数不正确', '当前租户信息缺失',
    '仓库不存在或不属于当前租户', '物料不存在或不属于当前租户',
    '批次不属于当前仓库', '批次不存在或不属于当前租户',
    '批次来源记录缺失或关联不一致', '库存余额记录缺失或不完整', '批次事实记录不完整',
    '库存数据读取失败，请联系管理员', '人员信息读取失败，请联系管理员'
  ].find(reason => message === `仓库批次查询失败：${reason}`
    || message === `仓库批次查询失败：${reason} 当前数据没有变化，请根据提示调整后重试。`)
  const reason = localReason || serviceReason
  if (!reason) return warehouseError(node, cause)
  console.error(`${node}：${reason}`, cause)
  return `${node}：${reason}`
}
