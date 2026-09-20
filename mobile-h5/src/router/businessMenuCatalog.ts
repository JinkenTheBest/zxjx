import type { PermissionMenu } from '@/api/auth'

export interface BusinessEntry {
  component: string
  title: string
  group: string
  icon: string
  path: string
  permission: string
}

// 只映射 PC 产品实际业务组件，不将组织权限、AI/BPM 配置映射到移动端。
export const businessMenuCatalog: BusinessEntry[] = [
  { component: 'project/dashboard/index', title: '经营驾驶舱', group: '经营', icon: 'chart-trending-o', path: '/dashboard', permission: 'project:dashboard:query' },
  { component: 'project/base/index', title: '项目档案', group: '项目', icon: 'folder-o', path: '/business/projects', permission: 'project:base:query' },
  { component: 'project/contract/index', title: '合同管理', group: '项目', icon: 'description', path: '/contracts', permission: 'project:contract:query' },
  { component: 'project/costapply/index', title: '费用申请', group: '申请', icon: 'gold-coin-o', path: '/business/cost-applications', permission: 'project:cost-apply:query' },
  { component: 'project/materialrequisition/index', title: '领料申请', group: '申请', icon: 'bag-o', path: '/business/material-applications', permission: 'project:material-requisition:query' },
  { component: 'project/quality/acceptanceapplication/index', title: '验收申请', group: '申请', icon: 'certificate', path: '/business/acceptance-applications', permission: 'project:acceptance-application:query' },
  { component: 'project/planapproval/index', title: '计划申请', group: '申请', icon: 'notes-o', path: '/business/plan-applications', permission: 'project:plan-approval:query' },
  { component: 'project/approval/index', title: '我的审批', group: '审批', icon: 'passed', path: '/approval/tasks', permission: 'project:approval:query' },
  { component: 'project/technicalprepare/index', title: '技术准备', group: '工序', icon: 'description', path: '/business/technical', permission: 'project:technical-prepare:query' },
  { component: 'project/processtemplate/index', title: '工序模板', group: '工序', icon: 'apps-o', path: '/business/process-templates', permission: 'project:process-template:query' },
  { component: 'project/processtask/index', title: '工序任务', group: '工序', icon: 'records-o', path: '/business/process-tasks', permission: 'project:process-task:query' },
  { component: 'project/dispatchhistory/index', title: '调度记录', group: '工序', icon: 'exchange', path: '/business/dispatch', permission: 'project:dispatch-history:query' },
  { component: 'project/process/handover/index', title: '交接审核', group: '工序', icon: 'exchange', path: '/process-handover/reviews', permission: 'project:process-handover:query' },
  { component: 'project/workreport/index', title: '工作汇报', group: '工序', icon: 'orders-o', path: '/work-reports', permission: 'project:work-report:query' },
  { component: 'project/material/index', title: '项目物料', group: '仓库', icon: 'bag-o', path: '/warehouse/materials', permission: 'project:material:query' },
  { component: 'project/material/inbound/index', title: '物料入库', group: '仓库', icon: 'down', path: '/warehouse/inbounds', permission: 'project:product-inbound:query' },
  { component: 'project/productoutbound/index', title: '成品出库', group: '仓库', icon: 'logistics', path: '/outbounds', permission: 'project:product-outbound:query' },
  { component: 'project/stockledger/index', title: '库存台账', group: '仓库', icon: 'balance-list-o', path: '/warehouse/stock-ledger', permission: 'project:stock-ledger:query' },
  { component: 'project/quality/acceptance/index', title: '质量验收', group: '质量', icon: 'passed', path: '/business/acceptance-records', permission: 'project:acceptance-record:query' },
  { component: 'project/reworkrecord/index', title: '返工记录', group: '质量', icon: 'replay', path: '/reworks', permission: 'project:rework-record:query' },
  { component: 'project/deliverysignoff/index', title: '客户签收', group: '交付', icon: 'certificate', path: '/delivery-signoff', permission: 'project:delivery-signoff:query' },
  { component: 'project/outsourcing/vendor/index', title: '外协供应商', group: '外协', icon: 'shop-o', path: '/outsourcing/vendors', permission: 'project:outsourcing-vendor:query' },
  { component: 'project/outsourcing/order/index', title: '外协订单', group: '外协', icon: 'description', path: '/outsourcing/orders', permission: 'project:outsourcing-order:query' },
  { component: 'project/outsourcing/issue/index', title: '外协发料', group: '外协', icon: 'logistics', path: '/outsourcing/issues', permission: 'project:outsourcing-issue:query' },
  { component: 'project/outsourcing/receipt/index', title: '外协收货', group: '外协', icon: 'bag-o', path: '/outsourcing/receipts', permission: 'project:outsourcing-receipt:query' },
  { component: 'project/outsourcing/reconciliation/index', title: '外协对账', group: '外协', icon: 'balance-list-o', path: '/outsourcing/reconciliations', permission: 'project:outsourcing-reconciliation:query' },
  { component: 'project/ai/dashboard', title: 'AI 洞察', group: '经营', icon: 'bulb-o', path: '/ai/insights', permission: 'project:ai:query' }
]

const normalizeComponent = (value: string) => value.replace(/\\/g, '/').replace(/^\/+/, '').replace(/\.vue$/i, '').toLowerCase()

export function collectMenuComponents(menus: PermissionMenu[]): Set<string> {
  const components = new Set<string>()
  const visit = (items: PermissionMenu[]) => {
    for (const item of items) {
      if (item.visible === false) continue
      if (item.component) components.add(normalizeComponent(item.component))
      // PC 对旧菜单的验收申请路径补齐组件；保持相同映射。
      else if ((item.path || '').replace(/^\/+/, '').replace(/^project\//i, '').toLowerCase() === 'acceptance-application') {
        components.add('project/quality/acceptanceapplication/index')
      }
      if (item.children) visit(item.children)
    }
  }
  visit(menus)
  return components
}

export function availableBusinessEntries(menus: PermissionMenu[], permissions: string[]): BusinessEntry[] {
  const components = collectMenuComponents(menus)
  const grants = new Set(permissions)
  // PC 的经营驾驶舱是静态首页，由同一权限直接控制，不在动态菜单树中。
  return businessMenuCatalog.filter((entry) => (entry.path === '/dashboard' || components.has(entry.component))
    && (grants.has('*:*:*') || grants.has(entry.permission)))
}
