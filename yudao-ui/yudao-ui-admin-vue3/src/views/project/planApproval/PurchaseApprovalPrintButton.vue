<template>
  <el-button v-print="printOptions" plain type="primary">
    <Icon class="mr-5px" icon="ep:printer" />打印采购单
  </el-button>
  <div class="purchase-print-source" aria-hidden="true">
    <article :id="printId" class="purchase-print-paper">
      <header class="purchase-print-heading">
        <h1>采购单</h1>
        <p>
          <span>采购名称：{{ purchase.planNo }}</span>
          <span>审批状态：{{ getStatusMeta(purchase.status).label }}</span>
        </p>
      </header>
      <dl class="purchase-print-fields">
        <div v-for="field in fields" :key="field.label">
          <dt>{{ field.label }}</dt>
          <dd>{{ field.value }}</dd>
        </div>
      </dl>

      <h2>采购物料明细</h2>
      <p v-if="!groups.length">暂无采购物料明细</p>
      <table v-for="group in groups" :key="group.key" class="purchase-print-items">
        <caption>
          <span>{{ group.label }}</span>
          <strong>采购金额 {{ amountWithUnit(group.items) }}</strong>
        </caption>
        <thead>
          <tr>
            <th scope="col">序号</th>
            <th scope="col">物料</th>
            <th scope="col">规格型号</th>
            <th scope="col">采购数量</th>
            <th scope="col">单价（元）</th>
            <th scope="col">金额（元）</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="(item, index) in group.items" :key="index">
            <td>{{ index + 1 }}</td>
            <td>{{ item.materialName || '名称不可用' }}</td>
            <td>{{ item.specModel || '—' }}</td>
            <td class="purchase-print-number">{{ formatQuantityDisplay(item.qty, '—') }} {{ item.unit }}</td>
            <td class="purchase-print-number">{{ item.unitPrice == null || item.unitPrice === '' ? '待采购定价' : item.unitPrice }}</td>
            <td class="purchase-print-number">{{ formatPurchaseLineAmount(item) }}</td>
          </tr>
        </tbody>
      </table>
      <p v-if="items.length" class="purchase-print-total">采购总金额 <strong>{{ amountWithUnit(items) }}</strong></p>
      <footer class="purchase-print-signature">
        <span>确认人：</span><span class="purchase-print-signature__line" aria-hidden="true"></span>
      </footer>
    </article>
  </div>
</template>

<script setup lang="ts">
import { computed, useId } from 'vue'
import type { ProjectPlanApprovalVO, ProjectPlanPurchaseItem } from '@/api/project/planApproval'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatDecimalDisplay, formatQuantityDisplay } from '@/utils/numberDisplay'
import { formatBusinessName } from '@/views/project/shared/businessDisplay'
import { getPlanApprovalTypeLabel, getStatusMeta } from './planApprovalTypes'
import { formatPurchaseLineAmount, groupPurchaseItems, isUnpricedPurchase, purchaseAmount } from './purchaseItems'

const props = defineProps<{ purchase: ProjectPlanApprovalVO }>()
const printId = `purchase-document-${useId().replace(/[^a-zA-Z0-9_-]/g, '-')}`
const printOptions = {
  id: printId,
  popTitle: '采购单',
  extraHead: '<style>@page { size: A4 portrait; margin: 0; } html { margin: 0; padding: 0; } body { margin: 0; padding: 0; } .purchase-print-paper { padding: 12mm; box-decoration-break: clone; -webkit-box-decoration-break: clone; } caption { break-after: avoid; } h2 { break-after: avoid; } thead { display: table-header-group; } tr { break-inside: avoid; }</style>',
  zIndex: 20003
}
const items = computed(() => props.purchase.purchaseItems ?? [])
const groups = computed(() => groupPurchaseItems(items.value))
const amountWithUnit = (lines: ProjectPlanPurchaseItem[]) => {
  const amount = purchaseAmount(lines)
  return amount === '待采购定价' ? amount : `${amount} 元`
}
const dateText = (value?: string) => formatDisplayDateTime(value, value ? '时间异常' : '—')
const fields = computed(() => {
  const purchase = props.purchase
  return [
    { label: '计划类型', value: getPlanApprovalTypeLabel(purchase.planType) },
    { label: '供应商', value: purchase.supplier || '—' },
    { label: '申请金额', value: isUnpricedPurchase(purchase) ? '待采购定价' : formatDecimalDisplay(purchase.amountText ?? purchase.amount, '—') },
    { label: '预算金额', value: formatDecimalDisplay(purchase.budgetText ?? purchase.budget, '—') },
    { label: '申请人', value: formatBusinessName(purchase.applicantUserName, purchase.applicantUserId) },
    { label: '申请部门', value: formatBusinessName(purchase.applicantDeptName, purchase.applicantDeptId) },
    { label: '提交时间', value: dateText(purchase.submitTime) },
    { label: '通过时间', value: dateText(purchase.approveTime) },
    { label: '创建时间', value: dateText(purchase.createTime) },
    ...(purchase.projectId ? [{ label: '项目名称', value: formatBusinessName(purchase.projectName, purchase.projectId) }] : [])
  ]
})
</script>

<style scoped>
.purchase-print-source { display: none; }
.purchase-print-paper { box-sizing: border-box; width: 100%; color: #172725; background: #fff; font-family: 'Microsoft YaHei', sans-serif; font-size: 11px; line-height: 1.6; }
.purchase-print-heading { margin-bottom: 14px; padding-bottom: 10px; border-bottom: 2px solid #203d36; }
.purchase-print-heading h1 { margin: 0 0 12px; font-size: 23px; font-weight: 600; text-align: center; letter-spacing: .2em; }
.purchase-print-heading p { display: flex; justify-content: space-between; gap: 12px; margin: 0; }
.purchase-print-heading p span { overflow-wrap: anywhere; }
.purchase-print-heading p span:last-child { flex: none; }
.purchase-print-fields { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 9px 20px; margin: 0 0 16px; }
.purchase-print-fields div { display: flex; gap: 8px; min-width: 0; }
.purchase-print-fields dt { flex: none; color: #53645f; }
.purchase-print-fields dd { margin: 0; min-width: 0; overflow-wrap: anywhere; }
.purchase-print-paper h2 { margin: 0 0 10px; font-size: 15px; }
.purchase-print-items { width: 100%; margin-bottom: 14px; border-collapse: collapse; table-layout: fixed; }
.purchase-print-items caption { padding-bottom: 6px; overflow-wrap: anywhere; text-align: left; }
.purchase-print-items caption strong { float: right; margin-inline-start: 12px; }
.purchase-print-items th, .purchase-print-items td { padding: 6px 7px; border: 1px solid #87958f; text-align: left; vertical-align: top; overflow-wrap: anywhere; }
.purchase-print-items th { background: #f0f4f1; }
.purchase-print-items th:first-child { width: 38px; }
.purchase-print-items .purchase-print-number { text-align: right; font-variant-numeric: tabular-nums; }
.purchase-print-total { margin: 0; text-align: right; font-size: 14px; break-inside: avoid; }
.purchase-print-total strong { margin-inline-start: 8px; }
.purchase-print-signature { display: flex; align-items: baseline; gap: 5px; margin-top: 18px; break-inside: avoid; }
.purchase-print-signature__line { width: 42mm; min-height: 1em; border-bottom: 1px solid #87958f; }
</style>
