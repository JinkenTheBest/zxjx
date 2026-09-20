const ISO_DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/

const parseIsoDate = (value: string, label: string) => {
  if (!ISO_DATE_PATTERN.test(value)) throw new Error(`${label}格式无效`)
  const [year, month, day] = value.split('-').map(Number)
  const date = new Date(Date.UTC(year, month - 1, day))
  if (date.getUTCFullYear() !== year || date.getUTCMonth() !== month - 1 || date.getUTCDate() !== day) {
    throw new Error(`${label}格式无效`)
  }
  return date
}

const formatIsoDate = (date: Date) => [
  date.getUTCFullYear(),
  String(date.getUTCMonth() + 1).padStart(2, '0'),
  String(date.getUTCDate()).padStart(2, '0')
].join('-')

const addMonthsClamped = (date: Date, months: number) => {
  const targetMonth = date.getUTCMonth() + months
  const targetYear = date.getUTCFullYear() + Math.floor(targetMonth / 12)
  const normalizedMonth = ((targetMonth % 12) + 12) % 12
  const lastDay = new Date(Date.UTC(targetYear, normalizedMonth + 1, 0)).getUTCDate()
  return new Date(Date.UTC(targetYear, normalizedMonth, Math.min(date.getUTCDate(), lastDay)))
}

export const deriveWarrantyPeriod = (outboundDate: string) => {
  const start = parseIsoDate(outboundDate, '出库日期')
  const end = addMonthsClamped(start, 6)
  end.setUTCDate(end.getUTCDate() - 1)
  return {
    warrantyStartDate: formatIsoDate(start),
    warrantyEndDate: formatIsoDate(end)
  }
}

export const assertWarrantyDates = (
  outboundDate: string,
  signoffDate: string,
  warrantyStartDate?: string,
  warrantyEndDate?: string
) => {
  const outbound = parseIsoDate(outboundDate, '出库日期')
  const signoff = parseIsoDate(signoffDate, '签收日期')
  if (signoff < outbound) throw new Error('签收日期不能早于出库日期')
  if (!warrantyStartDate && !warrantyEndDate) return
  if (!warrantyStartDate || !warrantyEndDate) throw new Error('质保开始日期和结束日期必须同时填写')
  const warrantyStart = parseIsoDate(warrantyStartDate, '质保开始日期')
  const warrantyEnd = parseIsoDate(warrantyEndDate, '质保结束日期')
  if (warrantyStart < outbound) throw new Error('质保开始日期不能早于出库日期')
  if (warrantyEnd < warrantyStart) throw new Error('质保结束日期不能早于质保开始日期')
}
