import { createRouter, createWebHistory } from 'vue-router'

import HomePage from '@/views/HomePage.vue'
import AllFeaturesPage from '@/views/AllFeaturesPage.vue'
import DashboardPage from '@/views/DashboardPage.vue'
import AiInsightsPage from '@/views/AiInsightsPage.vue'
import LoginPage from '@/views/LoginPage.vue'
import UserProfilePage from '@/views/UserProfilePage.vue'
import ApplyListPage from '@/views/ApplyListPage.vue'
import ApprovalDetailPage from '@/views/ApprovalDetailPage.vue'
import ApprovalTaskListPage from '@/views/ApprovalTaskListPage.vue'
import CostApplyFormPage from '@/views/CostApplyFormPage.vue'
import MaterialApplyFormPage from '@/views/MaterialApplyFormPage.vue'
import OutsourcingApplicationPage from '@/views/OutsourcingApplicationPage.vue'
import MyProcessPage from '@/views/MyProcessPage.vue'
import ProcessDetailPage from '@/views/ProcessDetailPage.vue'
import ProcessHandoverReviewPage from '@/views/ProcessHandoverReviewPage.vue'
import AcceptanceInboundPage from '@/views/AcceptanceInboundPage.vue'
import AcceptanceApplicationPage from '@/views/AcceptanceApplicationPage.vue'
import ContractListPage from '@/views/ContractListPage.vue'
import ContractDetailPage from '@/views/ContractDetailPage.vue'
import WorkReportFormPage from '@/views/WorkReportFormPage.vue'
import WorkReportListPage from '@/views/WorkReportListPage.vue'
import ReworkPage from '@/views/ReworkPage.vue'
import { fulfillmentRoutes } from './fulfillmentRoutes'
import { mobileNavigationGuard } from './mobileNavigationGuard'
import { warehouseRoutes } from './warehouseRoutes'
import { projectBusinessRoutes } from './projectBusinessRoutes'
import { applicationBusinessRoutes } from './applicationBusinessRoutes'
import { outsourcingRoutes } from './outsourcingRoutes'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/', redirect: '/home' },
    { path: '/login', name: 'Login', component: LoginPage, meta: { public: true } },
    { path: '/home', name: 'Home', component: HomePage },
    { path: '/features', name: 'AllFeatures', component: AllFeaturesPage },
    { path: '/applications', name: 'ApplicationCenter', component: AllFeaturesPage, props: { groupOnly: '申请' } },
    { path: '/dashboard', name: 'Dashboard', component: DashboardPage, meta: { permission: 'project:dashboard:query' } },
    { path: '/profile', name: 'UserProfile', component: UserProfilePage },
    { path: '/ai/insights', name: 'AiInsights', component: AiInsightsPage, meta: { permission: 'project:ai:query' } },
    { path: '/processes', name: 'MyProcess', component: MyProcessPage, meta: { permission: 'project:process-task:query' } },
    { path: '/processes/detail', name: 'ProcessDetail', component: ProcessDetailPage, meta: { permission: 'project:process-task:query' } },
    { path: '/process-handover/reviews', name: 'ProcessHandoverReviews', component: ProcessHandoverReviewPage, meta: { permission: 'project:process-handover:query' } },
    { path: '/acceptance/batch', redirect: '/acceptance/application/create' },
    { path: '/acceptance/application/create', name: 'AcceptanceApplicationCreate', component: AcceptanceApplicationPage, meta: { permission: 'project:acceptance-application:create' } },
    { path: '/acceptance/inbound', name: 'AcceptanceInbound', component: AcceptanceInboundPage, meta: { permission: 'project:product-inbound:create' } },
    { path: '/contracts', name: 'ContractList', component: ContractListPage, meta: { permission: 'project:contract:query' } },
    { path: '/contracts/detail', name: 'ContractDetail', component: ContractDetailPage, meta: { permission: 'project:contract:query' } },
    { path: '/work-report/create', name: 'WorkReportCreate', component: WorkReportFormPage, meta: { permission: 'project:work-report:create' } },
    { path: '/work-reports', name: 'WorkReportList', component: WorkReportListPage, meta: { permission: 'project:work-report:query' } },
    {
      path: '/applies',
      name: 'ApplyList',
      component: ApplyListPage,
      meta: { permissions: ['project:cost-apply:query', 'project:material-requisition:query', 'project:plan-approval:query'] }
    },
    { path: '/apply/cost/create', name: 'CostApplyCreate', component: CostApplyFormPage, meta: { permission: 'project:cost-apply:create' } },
    { path: '/apply/material/create', name: 'MaterialApplyCreate', component: MaterialApplyFormPage, meta: { permission: 'project:material-requisition:create' } },
    { path: '/apply/outsourcing/create', name: 'OutsourcingApplicationCreate', component: OutsourcingApplicationPage, meta: { permission: 'project:plan-approval:create' } },
    { path: '/approval/tasks', name: 'ApprovalTaskList', component: ApprovalTaskListPage, meta: { permission: 'project:approval:query' } },
    { path: '/approval/detail', name: 'ApprovalDetail', component: ApprovalDetailPage, meta: { permission: 'project:approval:query' } },
    ...fulfillmentRoutes,
    ...warehouseRoutes,
    ...projectBusinessRoutes,
    ...applicationBusinessRoutes,
    ...outsourcingRoutes,
    { path: '/reworks', name: 'Rework', component: ReworkPage, meta: { permission: 'project:rework-record:query' } }
  ],
  scrollBehavior: () => ({ top: 0 })
})

router.beforeEach(mobileNavigationGuard)

export default router
