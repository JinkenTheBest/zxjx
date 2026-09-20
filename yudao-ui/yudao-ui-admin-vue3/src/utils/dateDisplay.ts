/** 仅用于界面日期展示，不改变查询参数或提交值。 */
export const formatDisplayDate = (value: unknown, emptyText = '-') : string => {
  if (value == null || value === '') return emptyText
  let parts: unknown[] | undefined
  if (Array.isArray(value)) parts = value.slice(0, 3)
  if (typeof value === 'string') {
    const match = value.trim().match(/^(\d{4})[-/,](\d{1,2})[-/,](\d{1,2})(?:$|[T\s,])/)
    if (match) parts = match.slice(1, 4)
  }
  if (parts) {
    const [year, month, day] = parts.map(Number)
    if (![year, month, day].every(Number.isInteger) || year < 1000 || year > 9999) return emptyText
    const date = new Date(year, month - 1, day)
    if (date.getFullYear() !== year || date.getMonth() !== month - 1 || date.getDate() !== day) return emptyText
    return `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`
  }
  const timestamp = typeof value === 'number' ? value
    : typeof value === 'string' && /^-?\d+$/.test(value.trim()) ? Number(value) : NaN
  const date = value instanceof Date ? value
    : Number.isFinite(timestamp) ? new Date(Math.abs(timestamp) < 1e11 ? timestamp * 1000 : timestamp) : null
  if (!date || Number.isNaN(date.getTime())) return emptyText
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

/** 创建/更新时间展示：兼容时间戳、Java 日期数组和 ISO 字符串。 */
export const formatDisplayDateTime = (value: unknown, emptyText = '-'): string => {
  if (value == null || value === '') return emptyText
  let parts: unknown[] | undefined
  if (Array.isArray(value)) parts = value
  if (typeof value === 'string') {
    const match = value.trim().match(/^(\d{4})[-/,](\d{1,2})[-/,](\d{1,2})(?:[T\s,]+(\d{1,2})[:,](\d{1,2})(?:[:,](\d{1,2}))?)?(?:\.\d+)?$/)
    if (match) parts = match.slice(1, 7)
  }
  const pad = (part: number) => String(part).padStart(2, '0')
  if (parts) {
    const day = formatDisplayDate(parts, '')
    const [hour, minute, second] = parts.slice(3, 6).concat([0, 0, 0]).slice(0, 3).map(part => Number(part ?? 0))
    if (!day || ![hour, minute, second].every(Number.isInteger)
      || hour < 0 || hour > 23 || minute < 0 || minute > 59 || second < 0 || second > 59) return emptyText
    return `${day} ${pad(hour)}:${pad(minute)}:${pad(second)}`
  }
  const numeric = typeof value === 'number' ? value
    : typeof value === 'string' && /^-?\d+$/.test(value.trim()) ? Number(value) : NaN
  const date = value instanceof Date ? value
    : Number.isFinite(numeric) ? new Date(Math.abs(numeric) < 1e11 ? numeric * 1000 : numeric)
      : typeof value === 'string' && /^\d{4}-\d{2}-\d{2}T/.test(value) ? new Date(value) : null
  if (!date || Number.isNaN(date.getTime())) return emptyText
  return `${formatDisplayDate(date, emptyText)} ${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}
