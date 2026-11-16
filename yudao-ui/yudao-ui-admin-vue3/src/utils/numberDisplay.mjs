// 仅用于只读展示；不改写输入、计算值或提交数据。
const formatWithScale = (value, placeholder, decimalShift, scale) => {
  if (value == null || value === '') return placeholder
  const text = String(value).trim()
  if (decimalShift === 0 && /^[+-]?\d+$/.test(text)) return text
  const match = /^([+-]?)(\d*)(?:\.(\d*))?(?:e([+-]?\d+))?$/i.exec(text)
  if (!match || (!match[2] && !match[3])) return String(value)
  const exponent = Number(match[4] || 0) + decimalShift
  if (!Number.isSafeInteger(exponent) || Math.abs(exponent) > 1000) return String(value)
  const digits = match[2] + (match[3] || '')
  const point = match[2].length + exponent
  const integer = (point <= 0 ? '0' : digits.slice(0, point).padEnd(point, '0')).replace(/^0+(?=\d)/, '')
  const fraction = (point < 0 ? '0'.repeat(Math.min(-point, scale)) + digits : digits.slice(point)).slice(0, scale).replace(/0+$/, '')
  const sign = match[1] === '-' && (integer !== '0' || fraction) ? '-' : ''
  return `${sign}${integer}${fraction ? `.${fraction}` : ''}`
}

export const formatDecimalDisplay = (value, placeholder = '-', decimalShift = 0) =>
  formatWithScale(value, placeholder, decimalShift, 2)

export const formatQuantityDisplay = (value, placeholder = '-') =>
  formatWithScale(value, placeholder, 0, 4)

export const formatGroupedDecimalDisplay = (value, placeholder = '-') => {
  const text = formatDecimalDisplay(value, placeholder)
  return text.replace(/^(-?\d+)(?=\.|$)/, integer => integer.replace(/\B(?=(\d{3})+(?!\d))/g, ','))
}
