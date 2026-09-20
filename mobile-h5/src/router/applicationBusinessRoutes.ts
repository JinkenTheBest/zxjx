import type { RouteRecordRaw } from 'vue-router'
import ApplicationListPage from '@/views/applicationBusiness/ApplicationListPage.vue'
import ApplicationFormPage from '@/views/applicationBusiness/ApplicationFormPage.vue'
import AcceptanceRecordsPage from '@/views/applicationBusiness/AcceptanceRecordsPage.vue'
import AcceptanceProcessPage from '@/views/applicationBusiness/AcceptanceProcessPage.vue'
import {
  applicationDefinitions,
  type ApplicationKind,
} from '@/api/mobileApplicationBusiness'

export const applicationBusinessRoutes: RouteRecordRaw[] = [
  ...(Object.keys(applicationDefinitions) as ApplicationKind[]).flatMap(
    (kind): RouteRecordRaw[] => {
      const definition = applicationDefinitions[kind]
      return [
        {
          path: definition.path,
          component: ApplicationListPage,
          props: { kind },
          meta: { permission: `project:${definition.endpoint}:query` },
        },
        {
          path: `${definition.path}/form`,
          component: ApplicationFormPage,
          props: { kind },
          meta: {
            permissions: [
              `project:${definition.endpoint}:create`,
              `project:${definition.endpoint}:update`,
            ],
          },
        },
      ]
    },
  ),
  {
    path: '/business/acceptance-applications',
    component: AcceptanceRecordsPage,
    props: { isApplication: true },
    meta: { permission: 'project:acceptance-application:query' },
  },
  {
    path: '/business/acceptance-records',
    component: AcceptanceRecordsPage,
    props: { isApplication: false },
    meta: { permission: 'project:acceptance-record:query' },
  },
  {
    path: '/business/acceptance-applications/process',
    component: AcceptanceProcessPage,
    meta: { permission: 'project:acceptance-application:process' },
  },
]
