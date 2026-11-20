import type { PermissionMenu } from '@/api/auth'
import { acceptanceCreatePermission, acceptanceQueryPermission, isH5Acceptance } from './acceptanceAccess'

export interface BusinessEntry {
  component: string
  title: string
  group: string
  icon: string
  route?: string
  permission: string
}

export interface RoutedBusinessEntry extends BusinessEntry {
  route: string
}

const acceptanceApplicationComponent = 'project/quality/acceptanceapplication/index'
const acceptanceCreateComponent = 'project/quality/acceptanceapplication/create'

export const businessMenuCatalog: BusinessEntry[] = [
  { component: 'project/dashboard/index', title: '经营驾驶舱', group: '经营', icon: 'dashboard', route: '/pages/dashboard/index', permission: 'project:dashboard:query' },
  { component: 'project/customer/index', title: '客户管理', group: '项目', icon: 'profile', route: '/pages/customers/index', permission: 'project:customer:query' },
  { component: 'project/base/index', title: '项目档案', group: '项目', icon: 'project', route: '/pages/projects/index', permission: 'project:base:query' },
  { component: 'project/repairlabor/index', title: '维修普通工费', group: '工序', icon: 'expense', route: '/pages/repair-labor/index', permission: 'project:base:query' },
  { component: 'project/contract/index', title: '合同管理', group: '项目', icon: 'contract', route: '/pages/contracts/index', permission: 'project:contract:query' },
  { component: 'project/costapply/index', title: '费用申请', group: '申请', icon: 'expense', route: '/pages/applications/index?kind=cost', permission: 'project:cost-apply:query' },
  { component: 'project/materialrequisition/index', title: '领料申请', group: '申请', icon: 'requisition', route: '/pages/applications/index?kind=material', permission: 'project:material-requisition:query' },
  ...(isH5Acceptance ? [{ component: acceptanceCreateComponent, title: '发起初验', group: '申请', icon: 'acceptance', route: '/pages/acceptances/form', permission: acceptanceCreatePermission }] : []),
  { component: acceptanceApplicationComponent, title: isH5Acceptance ? '查看验收申请' : '验收申请', group: '申请', icon: 'acceptance', route: '/pages/acceptances/index?mode=application', permission: acceptanceQueryPermission },
  { component: 'project/purchaseapproval/index', title: '采购审批', group: '申请', icon: 'plan', route: '/pages/applications/index?kind=purchase', permission: 'project:plan-approval:query' },
  { component: 'project/planapproval/index', title: '计划申请', group: '申请', icon: 'plan', route: '/pages/applications/index?kind=plan', permission: 'project:plan-approval:query' },
  { component: 'project/approval/index', title: '我的审批', group: '审批', icon: 'approval', route: '/pages/approvals/index', permission: 'project:approval:query' },
  { component: 'project/technicalprepare/index', title: '技术准备', group: '工序', icon: 'technical', route: '/pages/technical/index', permission: 'project:technical-prepare:query' },
  { component: 'project/processtemplate/index', title: '工序模板', group: '工序', icon: 'template', route: '/pages/process-templates/index', permission: 'project:process-template:query' },
  { component: 'project/processtask/index', title: '工序任务', group: '工序', icon: 'task', route: '/pages/process-tasks/index', permission: 'project:process-task:query' },
  { component: 'project/dispatchhistory/index', title: '调度记录', group: '工序', icon: 'dispatch', route: '/pages/dispatch-history/index', permission: 'project:dispatch-history:query' },
  { component: 'project/process/handover/index', title: '交接审核', group: '工序', icon: 'handover', route: '/pages/handovers/index', permission: 'project:process-handover:query' },
  { component: 'project/workreport/index', title: '工作汇报', group: '工序', icon: 'report', route: '/pages/work-reports/index', permission: 'project:work-report:query' },
  { component: 'project/material/index', title: '项目物料', group: '仓库', icon: 'material', permission: 'project:material:query' },
  { component: 'project/material/inbound/index', title: '物料入库', group: '仓库', icon: 'inbound', permission: 'project:product-inbound:query' },
  { component: 'project/productoutbound/index', title: '成品出库', group: '仓库', icon: 'outbound', permission: 'project:product-outbound:query' },
  { component: 'project/stockledger/index', title: '库存台账', group: '仓库', icon: 'stock', permission: 'project:stock-ledger:query' },
  { component: 'project/quality/acceptance/index', title: '质量验收', group: '质量', icon: 'quality', route: '/pages/acceptances/index?mode=record', permission: 'project:acceptance-record:query' },
  { component: 'project/reworkrecord/index', title: '返工记录', group: '质量', icon: 'rework', route: '/pages/reworks/index', permission: 'project:rework-record:query' },
  { component: 'project/deliverysignoff/index', title: '客户签收', group: '交付', icon: 'signoff', permission: 'project:delivery-signoff:query' },
  { component: 'project/outsourcing/vendor/index', title: '外协供应商', group: '外协', icon: 'supplier', route: '/pages/outsourcing/index?type=vendor', permission: 'project:outsourcing-vendor:query' },
  { component: 'project/outsourcing/order/index', title: '外协订单', group: '外协', icon: 'outsource', route: '/pages/outsourcing/index?type=order', permission: 'project:outsourcing-order:query' },
  { component: 'project/outsourcing/issue/index', title: '外协发出', group: '外协', icon: 'issue', route: '/pages/outsourcing/index?type=issue', permission: 'project:outsourcing-issue:query' },
  { component: 'project/outsourcing/receipt/index', title: '外协返回', group: '外协', icon: 'receipt', route: '/pages/outsourcing/index?type=receipt', permission: 'project:outsourcing-receipt:query' },
  { component: 'project/outsourcing/reconciliation/index', title: '外协对账', group: '外协', icon: 'reconcile', route: '/pages/outsourcing/index?type=reconciliation', permission: 'project:outsourcing-reconciliation:query' },
  { component: 'project/monthlyexpense/index', title: '月度费用', group: '财务', icon: 'expense', route: '/pages/monthly-expense/index', permission: 'project:monthly-expense:query' },
  { component: 'project/costledger/index', title: '成本台账', group: '财务', icon: 'expense', route: '/pages/cost-ledger/index', permission: 'project:cost-ledger:query' },
  { component: 'project/companycost/index', title: '公司成本', group: '财务', icon: 'expense', route: '/pages/company-cost/index', permission: 'project:company-cost:query' },
  { component: 'project/freight/index', title: '运费管理', group: '财务', icon: 'outbound', route: '/pages/freight/index', permission: 'project:freight:query' },
  // 报表查询沿服务下发菜单进入；导出在页面另外校验原 export 权限。
  { component: 'project/report/index', title: '经营报表', group: '经营', icon: 'report', route: '/pages/reports/index', permission: '' },
  { component: 'project/ai/dashboard', title: 'AI 洞察', group: '经营', icon: 'ai', route: '/pages/ai-insights/index', permission: 'project:ai:query' }
]

const normalizeComponent = (value: string) => value.replace(/\\/g, '/').replace(/^\/+/, '').replace(/\.vue$/i, '').toLowerCase()

export const collectMenuComponents = (menus: PermissionMenu[]): Set<string> => {
  const components = new Set<string>()
  const visit = (items: PermissionMenu[]) => items.forEach((item) => {
    if (item.visible === false) return
    if (item.component) components.add(normalizeComponent(item.component))
    else if ((item.path || '').replace(/^\/+/, '').replace(/^project\//i, '').toLowerCase() === 'acceptance-application') {
      components.add(acceptanceApplicationComponent)
    }
    if (item.children) visit(item.children)
  })
  visit(menus)
  return components
}

export const availableBusinessEntries = (menus: PermissionMenu[], permissions: string[]): BusinessEntry[] => {
  const components = collectMenuComponents(menus)
  const grants = new Set(permissions)
  return businessMenuCatalog.filter((entry) => {
    const standaloneAcceptanceEntry = isH5Acceptance
      && (entry.component === acceptanceCreateComponent || entry.component === acceptanceApplicationComponent)
    return (standaloneAcceptanceEntry || entry.component === 'project/dashboard/index' || components.has(entry.component))
      && (entry.component === 'project/report/index' || grants.has('*:*:*') || grants.has(entry.permission))
  })
}

export const canAccessProjectReports = (menus: PermissionMenu[]): boolean =>
  collectMenuComponents(menus).has('project/report/index')

export const availableRoutedBusinessEntries = (
  menus: PermissionMenu[],
  permissions: string[]
): RoutedBusinessEntry[] => availableBusinessEntries(menus, permissions)
  .filter((entry): entry is RoutedBusinessEntry => Boolean(entry.route))
