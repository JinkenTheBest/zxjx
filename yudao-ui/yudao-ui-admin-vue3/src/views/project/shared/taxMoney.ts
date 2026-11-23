export type TaxMoneyValue = string | number | null | undefined

export const TAX_LOCK_HINT = '税率大于 0% 并保存后，不允许修改。默认 0% 表示尚未填写。'

const TAX_SCALE = 8
const PERCENT_BASE = 100n * 10n ** BigInt(TAX_SCALE)

function parseDecimal(value: unknown) {
  if (typeof value !== 'number' && typeof value !== 'string') return null
  const match = /^([+-]?)(\d+)(?:\.(\d+))?(?:e([+-]?\d+))?$/i.exec(String(value).trim())
  if (!match) return null
  const [, sign, whole, fraction = '', exponentText = '0'] = match
  const exponent = Number(exponentText)
  if (!Number.isInteger(exponent) || Math.abs(exponent) > 100) return null
  const scale = fraction.length - exponent
  const digits = BigInt(whole + fraction) * (sign === '-' ? -1n : 1n)
  return { digits: digits * 10n ** BigInt(Math.max(0, -scale)), scale: Math.max(0, scale) }
}

function formatScaled(digits: bigint, scale: number, fixed = false): string {
  const absolute = String(digits < 0n ? -digits : digits).padStart(scale + 1, '0')
  const sign = digits < 0n ? '-' : ''
  if (!scale) return sign + absolute
  const fraction = fixed ? absolute.slice(-scale) : absolute.slice(-scale).replace(/0+$/, '')
  return sign + absolute.slice(0, -scale) + (fraction ? `.${fraction}` : '')
}

function divideHalfUp(numerator: bigint, denominator: bigint): bigint {
  const sign = numerator < 0n ? -1n : 1n
  const magnitude = numerator * sign
  return sign * ((magnitude + denominator / 2n) / denominator)
}

export function taxRateError(value: TaxMoneyValue): string {
  const numericRate = typeof value === 'number' ? parseDecimal(value) : null
  const text = numericRate ? formatScaled(numericRate.digits, numericRate.scale) : String(value ?? '').trim()
  if (!text) return ''
  const rate = parseDecimal(text)
  if (!/^\d{1,3}(?:\.\d{1,8})?$/.test(text) || !rate || rate.digits > 100n * 10n ** BigInt(rate.scale)) {
    return '税率须为 0 至 100，最多 8 位小数'
  }
  return ''
}

export function taxRateText(value: TaxMoneyValue): string {
  const rate = parseDecimal(value)
  return rate ? formatScaled(rate.digits, rate.scale) : '0'
}

export function isTaxRateLocked(value: TaxMoneyValue): boolean {
  return (parseDecimal(value)?.digits ?? 0n) > 0n
}

export function calculateNetAmount(amount: TaxMoneyValue, rate: TaxMoneyValue): string | null {
  if (taxRateError(rate)) return null
  const tax = parseDecimal(rate)
  const gross = parseDecimal(amount)
  if (!gross || !tax || tax.digits <= 0n) return null
  const rateUnits = tax.digits * 10n ** BigInt(TAX_SCALE - tax.scale)
  const numerator = gross.digits * PERCENT_BASE * 10n ** BigInt(TAX_SCALE)
  const denominator = (PERCENT_BASE + rateUnits) * 10n ** BigInt(gross.scale)
  return formatScaled(divideHalfUp(numerator, denominator), TAX_SCALE, true)
}

export function formatTaxMoney(value: unknown, fractionDigits = TAX_SCALE, fixed = false): string {
  const amount = parseDecimal(value)
  if (!amount) return '—'
  const shift = fractionDigits - amount.scale
  const digits = shift < 0
    ? divideHalfUp(amount.digits, 10n ** BigInt(-shift))
    : amount.digits * 10n ** BigInt(shift)
  return formatScaled(digits, fractionDigits, fixed)
}

export function formatGroupedTaxMoneyTotal(value: unknown): string {
  return formatTaxMoney(value, 2, true).replace(/^(-?\d+)(?=\.|$)/, integer =>
    integer.replace(/\B(?=(\d{3})+(?!\d))/g, ','))
}

export function formatTaxMoneyPercent(value: unknown): string {
  const ratio = parseDecimal(value)
  return ratio ? `${formatTaxMoney(formatScaled(ratio.digits * 100n, ratio.scale), 2)}%` : '—'
}

export function sumEffectiveAmounts(values: TaxMoneyValue[]): string | null {
  let total = { digits: 0n, scale: 0 }
  for (const value of values) {
    const amount = parseDecimal(value)
    if (!amount) return null
    const scale = Math.max(total.scale, amount.scale)
    total = {
      digits: total.digits * 10n ** BigInt(scale - total.scale)
        + amount.digits * 10n ** BigInt(scale - amount.scale),
      scale
    }
  }
  return formatScaled(total.digits, total.scale)
}
