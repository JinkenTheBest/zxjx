import { beforeEach, describe, expect, it } from 'vitest'

import { PERMISSIONS_KEY, hasStoredPermission, storePermissions } from '@/utils/permissions'

describe('O7 fulfillment permission snapshot', () => {
  beforeEach(() => window.localStorage.clear())

  it('fails closed and distinguishes query from dangerous actions', () => {
    expect(hasStoredPermission('project:product-outbound:query')).toBe(false)
    storePermissions(['project:product-outbound:query', 'project:delivery-signoff:query'])

    expect(JSON.parse(window.localStorage.getItem(PERMISSIONS_KEY) || '[]')).toHaveLength(2)
    expect(hasStoredPermission('project:product-outbound:query')).toBe(true)
    expect(hasStoredPermission('project:product-outbound:update')).toBe(false)
    expect(hasStoredPermission('project:delivery-signoff:create')).toBe(false)
  })

  it('accepts the platform wildcard permission', () => {
    storePermissions(['*:*:*'])
    expect(hasStoredPermission('project:delivery-signoff:create')).toBe(true)
  })
})
