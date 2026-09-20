import type { RouteRecordRaw } from 'vue-router'
export const outsourcingRoutes: RouteRecordRaw[] = [
  {
    path: '/outsourcing/vendors',
    name: 'OutsourcingVendors',
    component: () => import('@/views/outsourcing/VendorPage.vue'),
    meta: { permission: 'project:outsourcing-vendor:query' },
  },
  {
    path: '/outsourcing/orders',
    name: 'OutsourcingOrders',
    component: () => import('@/views/outsourcing/OrderPage.vue'),
    meta: { permission: 'project:outsourcing-order:query' },
  },
  {
    path: '/outsourcing/issues',
    name: 'OutsourcingIssues',
    component: () => import('@/views/outsourcing/IssuePage.vue'),
    meta: { permission: 'project:outsourcing-issue:query' },
  },
  {
    path: '/outsourcing/receipts',
    name: 'OutsourcingReceipts',
    component: () => import('@/views/outsourcing/ReceiptPage.vue'),
    meta: { permission: 'project:outsourcing-receipt:query' },
  },
  {
    path: '/outsourcing/reconciliations',
    name: 'OutsourcingReconciliations',
    component: () => import('@/views/outsourcing/ReconciliationPage.vue'),
    meta: { permission: 'project:outsourcing-reconciliation:query' },
  },
]
