import type { CustomFieldEntry } from '@/components/CustomFieldsEditor.vue'

export const eventValue = (event: Event | { detail: { value: unknown } }): string => {
  const value = (event as Event & { detail?: { value?: unknown } }).detail?.value
  return typeof value === 'string' ? value : ''
}

export const formatDate = (value: unknown, withTime = false): string => {
  if (value === null || value === undefined || value === '') return '—'
  if (Array.isArray(value)) {
    const parts = value.map(String)
    const date = `${parts[0]}-${parts[1]?.padStart(2, '0')}-${parts[2]?.padStart(2, '0')}`
    return withTime && parts[3] !== undefined ? `${date} ${parts[3].padStart(2, '0')}:${(parts[4] || '0').padStart(2, '0')}` : date
  }
  const date = new Date(value as string | number)
  if (Number.isNaN(date.getTime())) return String(value)
  const pad = (number: number) => String(number).padStart(2, '0')
  const result = `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
  return withTime ? `${result} ${pad(date.getHours())}:${pad(date.getMinutes())}` : result
}

export const formatNumber = (value: unknown): string => value === null || value === undefined || value === '' ? '—' : String(value)
export const progressPresentation = (value: unknown): { label: string; width: number; available: boolean } => {
  const text = typeof value === 'string' || typeof value === 'number' ? String(value).trim() : ''
  const percent = Number(text)
  if (!text || !Number.isFinite(percent)) return { label: '—', width: 0, available: false }
  return { label: `${text}%`, width: Math.min(100, Math.max(0, percent)), available: true }
}
export const today = (): string => {
  const now = new Date()
  const pad = (number: number) => String(number).padStart(2, '0')
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
}
export const toCustomEntries = (value?: Record<string, unknown>): CustomFieldEntry[] => Object.entries(value || {}).map(([key, item]) => ({ key, value: item == null ? '' : String(item) }))
export const customEntriesError = (entries: CustomFieldEntry[]): string => {
  const names = new Set<string>()
  for (const [index, entry] of entries.entries()) {
    const name = entry.key.trim()
    if (!name && !entry.value.trim()) continue
    if (!name) return `第 ${index + 1} 个补充字段名称不能为空`
    if (names.has(name)) return `补充字段“${name}”重复`
    names.add(name)
  }
  return ''
}
export const fromCustomEntries = (value: CustomFieldEntry[]): Record<string, string> => Object.fromEntries(value.filter((item) => item.key.trim()).map((item) => [item.key.trim(), item.value]))
export const createRequestId = (prefix: string): string => `${prefix}-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`
