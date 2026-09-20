const SCALE = 4
const DECIMAL_PATTERN = /^([+-]?)(\d+)(?:\.(\d+))?$/

export const toScaledQuantity = (value) => {
  if (typeof value === 'number') {
    if (!Number.isFinite(value) || Math.abs(value) > Number.MAX_SAFE_INTEGER) {
      throw new TypeError('请输入有效数量；大数必须使用十进制字符串')
    }
  }

  const normalizedValue = String(value)
  const matched = DECIMAL_PATTERN.exec(normalizedValue)
  if (!matched) throw new TypeError('请输入有效数量')

  const [, sign, integerPart, fractionPart = ''] = matched
  if (fractionPart.length > SCALE) throw new RangeError('数量最多 4 位小数')

  const scaledValue = BigInt(`${integerPart}${fractionPart.padEnd(SCALE, '0')}`)
  return sign === '-' ? -scaledValue : scaledValue
}

export const quantitiesEqual = (left, right) => toScaledQuantity(left) === toScaledQuantity(right)

export const quantityExceeds = (left, right) => toScaledQuantity(left) > toScaledQuantity(right)
