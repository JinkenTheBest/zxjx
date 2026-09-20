export interface OutsourcingRemarkOptions {
  required?: boolean
}

export const normalizeOutsourcingRemark = (value = '', options: OutsourcingRemarkOptions = {}) => {
  const normalized = value.trim()
  if (options.required && !normalized) throw new Error('备注不能为空')
  if (Array.from(normalized).length > 500) throw new Error('备注不能超过 500 个 Unicode 码点')
  return normalized
}
