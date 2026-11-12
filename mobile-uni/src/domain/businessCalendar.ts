export const parseCalendarDate = (value: string): { year: number; month: number; day: number } | undefined => {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value)
  if (!match) return undefined
  const year = Number(match[1]), month = Number(match[2]), day = Number(match[3])
  const date = new Date(Date.UTC(year, month - 1, day))
  return date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 && date.getUTCDate() === day ? { year, month, day } : undefined
}

export const dateAllowed = (value: string, start = '', end = ''): boolean => Boolean(parseCalendarDate(value))
  && (!start || Boolean(parseCalendarDate(start)) && value >= start)
  && (!end || Boolean(parseCalendarDate(end)) && value <= end)

export const shiftMonth = (year: number, month: number, delta: number): { year: number; month: number } => {
  const date = new Date(Date.UTC(year, month - 1 + delta, 1))
  return { year: date.getUTCFullYear(), month: date.getUTCMonth() + 1 }
}

export const calendarMonth = (year: number, month: number): Array<{ value: string; day: number; inMonth: boolean }> => {
  const first = new Date(Date.UTC(year, month - 1, 1))
  const offset = (first.getUTCDay() + 6) % 7
  return Array.from({ length: 42 }, (_, index) => {
    const date = new Date(Date.UTC(year, month - 1, index - offset + 1))
    const pad = (value: number) => String(value).padStart(2, '0')
    return { value: `${date.getUTCFullYear()}-${pad(date.getUTCMonth() + 1)}-${pad(date.getUTCDate())}`, day: date.getUTCDate(), inMonth: date.getUTCMonth() === month - 1 }
  })
}
