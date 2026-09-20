import { describe, expect, it } from 'vitest'

describe('mobile routes', () => {
  it('registers dashboard, process, report, apply and approval mobile pages', async () => {
    const router = (await import('@/router')).default
    const paths = router.getRoutes().map((route) => route.path)

    expect(paths).toContain('/home')
    expect(paths).toContain('/profile')
    expect(paths).toContain('/processes')
    expect(paths).toContain('/processes/detail')
    expect(paths).toContain('/work-report/create')
    expect(paths).toContain('/work-reports')
    expect(paths).toContain('/applies')
    expect(paths).toContain('/ai/insights')
    expect(paths).toContain('/apply/cost/create')
    expect(paths).toContain('/apply/material/create')
    expect(paths).toContain('/approval/tasks')
    expect(paths).toContain('/approval/detail')
    expect(paths).toContain('/process-handover/reviews')
    expect(paths).toContain('/acceptance/batch')
    expect(paths).toContain('/acceptance/inbound')
    expect(paths).toContain('/reworks')
    expect(paths).toContain('/contracts')
    expect(paths).toContain('/contracts/detail')
  }, 10000)
})
