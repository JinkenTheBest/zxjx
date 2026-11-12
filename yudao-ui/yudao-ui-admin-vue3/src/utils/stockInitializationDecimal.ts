import { toScaledQuantity } from '@/views/project/shared/quantity.mjs'

export class StockInitializationValidationError extends Error {
  constructor(reason: string) { super(`首次库存初始化失败：${reason}`) }
}

export const parseInitializationQuantity = (value: unknown): bigint => {
  if (typeof value !== 'string' || !/^\d+(?:\.\d+)?$/.test(value.trim())) throw new StockInitializationValidationError('初始数量格式不正确')
  let quantity: bigint
  try { quantity = toScaledQuantity(value.trim()) }
  catch { throw new StockInitializationValidationError('初始数量最多14位整数和4位小数') }
  return quantity
}

const parseDecimal = (value: unknown, integers: number, scale: number, field: string, allowZero = false): bigint => {
  if (typeof value !== 'string' || !/^\d+(?:\.\d+)?$/.test(value.trim())) throw new StockInitializationValidationError(`${field}格式不正确`)
  const [whole, fraction = ''] = value.trim().split('.')
  const integer = whole.replace(/^0+(?=\d)/, '')
  if (integer.length > integers || fraction.length > scale) throw new StockInitializationValidationError(`${field}最多${integers}位整数和${scale}位小数`)
  const result = BigInt(integer + fraction.padEnd(scale, '0'))
  if (!allowZero && result === 0n) throw new StockInitializationValidationError(`${field}必须大于零`)
  return result
}
export const parseInitializationPrice = (value: unknown) => parseDecimal(value, 16, 8, '初始单价')
export const parseInitializationAmount = (value: unknown) => parseDecimal(value, 30, 12, '初始金额', true)
export const formatInitializationAmount = (value: unknown): string => {
  const cents = (parseInitializationAmount(value) + 5000000000n) / 10000000000n
  return `${cents / 100n}.${String(cents % 100n).padStart(2, '0')}`
}
export const formatInitializationUnitPrice = (value: unknown): string => {
  const price = parseInitializationPrice(value)
  return `${price / 100000000n}.${String(price % 100000000n).padStart(8, '0')}`
}
