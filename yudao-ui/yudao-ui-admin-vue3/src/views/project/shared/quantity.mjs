export const QUANTITY_SCALE = 4

export const toScaledQuantity = (value) => {
  if (typeof value === 'number' && !Number.isFinite(value)) {
    throw new TypeError('quantity must be finite')
  }
  const normalized =
    typeof value === 'number' ? value.toFixed(QUANTITY_SCALE) : String(value).trim()
  const match = /^([+-]?)(\d+)(?:\.(\d+))?$/.exec(normalized)
  if (!match) throw new TypeError('quantity format is invalid')
  const integerPart = match[2].replace(/^0+(?=\d)/, '')
  const fractionPart = match[3] ?? ''
  if (fractionPart.length > QUANTITY_SCALE) {
    throw new RangeError('quantity has too many decimal places')
  }
  if (integerPart.length > 14) {
    throw new RangeError('quantity exceeds DECIMAL(18,4)')
  }
  const scaledValue = BigInt(integerPart) * 10000n + BigInt(fractionPart.padEnd(4, '0') || '0')
  return match[1] === '-' ? -scaledValue : scaledValue
}

export const quantitiesEqual = (left, right) => toScaledQuantity(left) === toScaledQuantity(right)

export const quantityExceeds = (left, right) => toScaledQuantity(left) > toScaledQuantity(right)

export const sumScaledQuantities = (values) =>
  values.reduce((total, value) => total + toScaledQuantity(value), 0n)
