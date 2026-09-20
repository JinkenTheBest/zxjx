import { describe, expect, it } from 'vitest'
import { assertWarrantyDates, deriveWarrantyPeriod } from '@/utils/warrantyDates'

describe('delivery signoff warranty dates', () => {
  it('defaults to six inclusive calendar months from outbound date', () => {
    expect(deriveWarrantyPeriod('2026-07-31')).toEqual({
      warrantyStartDate: '2026-07-31',
      warrantyEndDate: '2027-01-30'
    })
    expect(deriveWarrantyPeriod('2024-08-31')).toEqual({
      warrantyStartDate: '2024-08-31',
      warrantyEndDate: '2025-02-27'
    })
    expect(deriveWarrantyPeriod('2023-08-31')).toEqual({
      warrantyStartDate: '2023-08-31',
      warrantyEndDate: '2024-02-28'
    })
  })

  it('rejects a signoff before outbound and a reversed warranty range', () => {
    expect(() => assertWarrantyDates('2026-07-09', '2026-07-08', '2026-07-09', '2027-01-08'))
      .toThrow('签收日期不能早于出库日期')
    expect(() => assertWarrantyDates('2026-07-09', '2026-07-09', '2026-07-10', '2026-07-09'))
      .toThrow('质保结束日期不能早于质保开始日期')
    expect(() => assertWarrantyDates('2026-07-09', '2026-07-09', '2026-07-08', '2027-01-07'))
      .toThrow('质保开始日期不能早于出库日期')
  })

  it('rejects a missing outbound date explicitly', () => {
    expect(() => deriveWarrantyPeriod(undefined as unknown as string)).toThrow('出库日期格式无效')
  })
})
