import type { ProjectPlanApprovalVO } from '@/api/project/planApproval'
import { formatTaxMoney } from '@/views/project/shared/taxMoney'
import { normalizePlanApprovalType } from './planApprovalTypes'
import { isUnpricedPurchase } from './purchaseItems'

export const formatPlanApprovalAmount = (plan: ProjectPlanApprovalVO) =>
  isUnpricedPurchase(plan)
    ? '待采购定价'
    : formatTaxMoney(plan.effectiveAmount ?? plan.netAmount ?? plan.amountText ?? plan.amount)

export const getPlanApprovalBudget = (plan: ProjectPlanApprovalVO) => {
  const budget = plan.budgetText ?? plan.budget
  return ['purchase', 'outsourcing'].includes(normalizePlanApprovalType(plan.planType || ''))
    ? budget
    : plan.effectiveBudget ?? plan.netBudget ?? budget
}

export const formatPlanApprovalBudget = (plan: ProjectPlanApprovalVO) =>
  formatTaxMoney(getPlanApprovalBudget(plan))
