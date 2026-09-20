/** 仅用于页面展示：按十进制字符截断，保留最多两位小数，不改变原始值。 */
export const formatDisplayNumber = (value: unknown, emptyText = '—', decimalShift = 0): string => {
  if (value == null || value === '') return emptyText
  const text = String(value).trim()
  const match = text.match(/^([+-]?)(\d*)(?:\.(\d*))?(?:[eE]([+-]?\d+))?$/)
  if (!match || !(match[2] || match[3])) return text
  if (!text.includes('.') && !match[4] && decimalShift === 0) return text
  const exponent = Number(match[4] || 0) + decimalShift
  if (!Number.isSafeInteger(exponent) || Math.abs(exponent) > 1000) return text
  const digits = match[2] + (match[3] || '')
  const point = match[2].length + exponent
  const integer = (point <= 0 ? '0' : digits.slice(0, point).padEnd(point, '0')).replace(/^0+(?=\d)/, '')
  const fraction = (point < 0 ? '0'.repeat(-point) + digits : digits.slice(point)).slice(0, 2).replace(/0+$/, '')
  const sign = match[1] === '-' && (integer !== '0' || fraction) ? '-' : ''
  return `${sign}${integer}${fraction ? `.${fraction}` : ''}`
}

/** 金额沿用千位分隔，不经过 Number 转换而损失精度。 */
export const formatGroupedDisplayNumber = (value: unknown, emptyText = '—'): string => {
  const text = formatDisplayNumber(value, emptyText)
  if (!/^-?\d+(?:\.\d+)?$/.test(text)) return text
  const [integer, fraction] = text.split('.')
  return integer.replace(/\B(?=(\d{3})+(?!\d))/g, ',') + (fraction ? `.${fraction}` : '')
}
