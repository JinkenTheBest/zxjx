import type { RouteRecordRaw } from 'vue-router'
export const projectBusinessRoutes: RouteRecordRaw[] = [
  {
    path: '/business/projects',
    name: 'BusinessProjects',
    component: () => import('@/views/projectBusiness/ProjectsPage.vue'),
    meta: { permission: 'project:base:query' }
  },
  {
    path: '/business/technical',
    name: 'BusinessTechnical',
    component: () => import('@/views/projectBusiness/TechnicalPage.vue'),
    meta: { permission: 'project:technical-prepare:query' }
  },
  {
    path: '/business/process-templates',
    name: 'BusinessProcessTemplates',
    component: () => import('@/views/projectBusiness/ProcessTemplatesPage.vue'),
    meta: { permission: 'project:process-template:query' }
  },
  {
    path: '/business/process-tasks',
    name: 'BusinessProcessTasks',
    component: () => import('@/views/projectBusiness/ProcessTasksPage.vue'),
    meta: { permission: 'project:process-task:query' }
  },
  {
    path: '/business/dispatch',
    name: 'BusinessDispatch',
    component: () => import('@/views/projectBusiness/DispatchPage.vue'),
    meta: { permission: 'project:dispatch-history:query' }
  }
]
