import type { RouteRecordRaw } from 'vue-router'

import DeliverySignoffPage from '@/views/DeliverySignoffPage.vue'
import ProductOutboundPage from '@/views/ProductOutboundPage.vue'

export const fulfillmentRoutes: RouteRecordRaw[] = [
  {
    path: '/outbounds',
    name: 'ProductOutbound',
    component: ProductOutboundPage,
    meta: { permission: 'project:product-outbound:query' }
  },
  {
    path: '/delivery-signoff',
    name: 'DeliverySignoff',
    component: DeliverySignoffPage,
    meta: { permission: 'project:delivery-signoff:query' }
  }
]
