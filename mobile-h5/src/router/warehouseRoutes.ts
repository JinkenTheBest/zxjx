import type { RouteRecordRaw } from 'vue-router'
export const warehouseRoutes: RouteRecordRaw[] = [
  {
    path: '/warehouse/materials',
    component: () => import('@/views/warehouse/MaterialsPage.vue'),
    meta: { permission: 'project:material:query' }
  },
  {
    path: '/warehouse/inbounds',
    component: () => import('@/views/warehouse/InboundsPage.vue'),
    meta: { permission: 'project:product-inbound:query' }
  },
  {
    path: '/warehouse/inbounds/new',
    component: () => import('@/views/warehouse/InboundFormPage.vue'),
    meta: { permission: 'project:product-inbound:create' }
  },
  {
    path: '/warehouse/inbounds/:id/edit',
    component: () => import('@/views/warehouse/InboundFormPage.vue'),
    meta: { permission: 'project:product-inbound:update' }
  },
  {
    path: '/warehouse/stock-ledger',
    component: () => import('@/views/warehouse/StockLedgerPage.vue'),
    meta: { permission: 'project:stock-ledger:query' }
  }
]
