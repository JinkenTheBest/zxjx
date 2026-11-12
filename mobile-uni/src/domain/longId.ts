const LONG_MAX = '9223372036854775807'

export const normalizeLongId = (value: unknown): string | undefined => {
  if (typeof value === 'number') {
    if (!Number.isSafeInteger(value) || value <= 0) return undefined
    return String(value)
  }
  if (typeof value !== 'string') return undefined
  let text = value.trim()
  if (!/^\d+$/.test(text)) return undefined
  text = text.replace(/^0+/, '') || '0'
  if (text === '0' || text.length > LONG_MAX.length || (text.length === LONG_MAX.length && text > LONG_MAX)) return undefined
  return text
}
