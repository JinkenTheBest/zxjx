type Decimal = string | number | null | undefined

export const TAX_RATE_NOTE = '税率大于 0% 并保存后，不允许修改。默认 0% 表示尚未填写。'

const SCALE = 100000000n
const BASIS = 100n * SCALE

const decimalText = (value: Decimal): string => {
  const text = String(value ?? '').trim()
  const scientific = /^(-?)(\d+)(?:\.(\d+))?[eE]([+-]?\d+)$/.exec(text)
  if (!scientific) return text
  const [, sign, whole, fraction = '', exponent] = scientific
  const shift = Number(exponent)
  if (Math.abs(shift) > 32) return text
  const digits = whole + fraction
  const point = whole.length + shift
  if (point <= 0) return `${sign}0.${'0'.repeat(-point)}${digits}`
  if (point >= digits.length) return sign + digits.padEnd(point, '0')
  return `${sign}${digits.slice(0, point)}.${digits.slice(point)}`
}

const units = (value: Decimal): bigint | undefined => {
  const match = /^(-)?(\d+)(?:\.(\d{1,8}))?$/.exec(String(value ?? '').trim())
  if (!match) return undefined
  const amount = BigInt(match[2]) * SCALE + BigInt((match[3] ?? '').padEnd(8, '0'))
  return match[1] ? -amount : amount
}

const formatUnits = (value: bigint, places: number): string => {
  const sign = value < 0n ? '-' : ''
  const digits = (value < 0n ? -value : value).toString().padStart(places + 1, '0')
  return `${sign}${digits.slice(0, -places)}.${digits.slice(-places)}`
}

const divideHalfUp = (numerator: bigint, denominator: bigint): bigint =>
  numerator < 0n
    ? -divideHalfUp(-numerator, denominator)
    : (numerator * 2n + denominator) / (denominator * 2n)

export const taxRateError = (value: Decimal): string => {
  if (!String(value ?? '').trim()) return ''
  const rate = units(value)
  return rate === undefined || rate < 0n || rate > BASIS
    ? '税率须为 0 至 100，最多 8 位小数' : ''
}

export const savedTaxRate = (value: Decimal): string => decimalText(value) || '0'

export const isSavedTaxRateLocked = (value: Decimal): boolean => (units(decimalText(value)) ?? 0n) > 0n

export const deriveTaxAmount = (gross: Decimal, taxRate: Decimal): string | undefined => {
  const rate = units(taxRate)
  const amount = units(gross)
  if (amount === undefined || rate === undefined || rate <= 0n || rate > BASIS) return undefined
  return formatUnits(divideHalfUp(amount * BASIS, BASIS + rate), 8)
}

export const effectiveAmount = (gross: Decimal, net: Decimal): Decimal => {
  const amount = net ?? gross
  return amount == null ? amount : decimalText(amount)
}

export const formatTaxDetail = (value: Decimal, unit: '元' | '%' = '元'): string => {
  const match = /^(-?)(\d+)(?:\.(\d+))?$/.exec(decimalText(value))
  if (!match) return '—'
  const [, sign, whole, fraction = ''] = match
  const text = fraction.length > 8
    ? formatUnits((sign ? -1n : 1n) * (BigInt(whole + fraction.slice(0, 8)) + (fraction[8] >= '5' ? 1n : 0n)), 8)
    : match[0]
  const amount = text.includes('.') ? text.replace(/0+$/, '').replace(/\.$/, '') : text
  return unit === '%' ? `${amount}%` : `${amount} 元`
}

export const sumTaxAmounts = (values: Decimal[]): string | undefined => {
  let total = 0n
  for (const value of values) {
    const amount = units(decimalText(value))
    if (amount === undefined) return undefined
    total += amount
  }
  return formatUnits(total, 8)
}

export const formatTaxTotal = (value: unknown): string => {
  if (typeof value !== 'string' && typeof value !== 'number') return '—'
  const match = /^(-)?(\d+)(?:\.(\d+))?$/.exec(decimalText(value))
  if (!match) return '—'
  const fraction = (match[3] ?? '').padEnd(3, '0')
  const cents = BigInt(match[2]) * 100n + BigInt(fraction.slice(0, 2)) + (fraction[2] >= '5' ? 1n : 0n)
  return formatUnits(match[1] ? -cents : cents, 2)
}
