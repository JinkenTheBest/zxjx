import type { DashboardNumber } from '@/api/dashboard'
import { formatTaxTotal } from './taxAmount'

export const dashboardNumber = (value: DashboardNumber): number | undefined => {
  if (value == null || typeof value === 'string' && !value.trim()) return undefined
  const number = Number(value)
  return Number.isFinite(number) ? number : undefined
}
export const dashboardMoney = (value: DashboardNumber): string => {
  const amount = formatTaxTotal(value)
  return amount === '—' ? amount : `¥${amount.replace(/\B(?=(\d{3})+(?!\d))/g, ',')}`
}
export const dashboardCount = (value: DashboardNumber): string => {
  const number = dashboardNumber(value)
  return number === undefined ? '—' : String(Math.round(number))
}
export const chartWidth = (value: DashboardNumber, max: number): number => {
  const number = dashboardNumber(value)
  return number === undefined || max <= 0 ? 0 : Math.min(100, Math.max(0, number / max * 100))
}
export const progressRing = (value: DashboardNumber): { label: string; first: number; second: number } => {
  const number = dashboardNumber(value)
  if (number === undefined) return { label: '—', first: 0, second: 0 }
  const degrees = Math.min(100, Math.max(0, number)) * 3.6
  return { label: `${number}%`, first: Math.min(180, degrees), second: Math.max(0, degrees - 180) }
}
