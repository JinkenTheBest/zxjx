<template>
  <el-button v-print="printOptions" :disabled="disabled || !documentNo || !items.length" plain type="primary"><Icon icon="ep:printer" />打印单据</el-button>
  <div class="stock-print-source" aria-hidden="true">
    <article :id="printId" class="stock-print-paper">
      <header class="stock-print-heading"><h1>{{ title }}</h1><p>单号：{{ documentNo }}<span>状态：{{ status }}</span></p></header>
      <dl class="stock-print-fields"><div v-for="field in fields" :key="field.label"><dt>{{ field.label }}</dt><dd>{{ display(field.value) }}</dd></div></dl>
      <table class="stock-print-table">
        <thead><tr><th class="stock-print-index">序号</th><th>名称</th><th>规格型号</th><th>仓库</th><th>单位</th><th>数量</th><th>{{ priceLabel || '单价（元）' }}</th><th>{{ amountLabel || '金额（元）' }}</th><th>备注</th></tr></thead>
        <tbody><tr v-for="(item, index) in items" :key="index"><td>{{ index + 1 }}</td><td>{{ display(item.productName || item.materialName) }}</td><td>{{ display(item.specModel) }}</td><td>{{ display(item.warehouseName) }}</td><td>{{ display(item.unit) }}</td><td class="stock-print-number">{{ decimal(item.qty) }}</td><td class="stock-print-number">{{ price(item.netUnitPrice ?? item.unitPrice) }}</td><td class="stock-print-number">{{ amount(item.netAmount ?? item.amount) }}</td><td>{{ display(item.remark) }}</td></tr></tbody>
      </table>
      <p class="stock-print-remark"><strong>单据备注：</strong>{{ display(remark) }}</p>
      <div class="stock-print-confirm"><span>确认人：{{ display(confirmedBy) }}</span><span>确认时间：{{ display(confirmedAt) }}</span></div>
      <footer class="stock-print-signatures"><span>经办人：________________</span><span>仓库：{{ warehouseNames || '未记录' }}</span><span>交接 / 签收：________________</span></footer>
    </article>
  </div>
</template>

<script setup lang="ts">
import { computed, useId } from 'vue'
export interface StockPrintItem {
  productName?: unknown
  materialName?: unknown
  specModel?: unknown
  warehouseName?: unknown
  unit?: unknown
  qty?: unknown
  unitPrice?: unknown
  amount?: unknown
  netUnitPrice?: unknown
  netAmount?: unknown
  remark?: unknown
}
const props = defineProps<{
  title: string
  documentNo: string
  status: string
  fields: { label: string; value: unknown }[]
  items: StockPrintItem[]
  remark?: string
  confirmedBy?: string
  confirmedAt?: string
  priceLabel?: string
  amountLabel?: string
  disabled?: boolean
}>()
const warehouseNames = computed(() => [...new Set(props.items.map(item => typeof item.warehouseName === 'string' ? item.warehouseName.trim() : '').filter(Boolean))].join('、'))
const printId = `stock-document-${useId().replace(/[^a-zA-Z0-9_-]/g, '-')}`
const printOptions = {
  id: printId,
  popTitle: '出入库单据',
  extraHead: '<style>@page { size: A4 landscape; margin: 0; } html { margin: 0; padding: 0; } body { margin: 0; padding: 0; } .stock-print-paper { width: 100%; padding: 12mm; box-decoration-break: clone; -webkit-box-decoration-break: clone; } thead { display: table-header-group; } tr { break-inside: avoid; } </style>',
  zIndex: 20003
}
const display = (value: unknown) => value === null || value === undefined || value === '' ? '—' : String(value)
// 打印保留接口原始精度；通用两位展示会截掉小数量和八位单价。
const decimal = display
const price = (value: unknown) => value === null ? '未定价' : decimal(value)
const amount = (value: unknown) => value === null ? '未计价' : decimal(value)
</script>

<style scoped>
.stock-print-source { display: none; }
.stock-print-paper { box-sizing: border-box; color: #172725; background: #fff; font-family: 'Microsoft YaHei', sans-serif; font-size: 11px; line-height: 1.6; }
.stock-print-heading { margin-bottom: 14px; padding-bottom: 12px; border-bottom: 2px solid #203d36; }
.stock-print-heading h1 { margin: 0 0 12px; font-size: 24px; font-weight: 600; text-align: center; letter-spacing: .2em; }
.stock-print-heading p { display: flex; justify-content: space-between; margin: 0; }
.stock-print-fields { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 9px 20px; margin: 0 0 16px; }
.stock-print-fields div { display: flex; gap: 8px; min-width: 0; }
.stock-print-fields dt { flex: none; color: #53645f; }
.stock-print-fields dd { margin: 0; overflow-wrap: anywhere; }
.stock-print-table { width: 100%; border-collapse: collapse; table-layout: fixed; }
.stock-print-table th, .stock-print-table td { padding: 8px 7px; border: 1px solid #87958f; vertical-align: top; overflow-wrap: anywhere; white-space: pre-wrap; }
.stock-print-table th { background: #f0f4f1; font-weight: 600; text-align: left; }
.stock-print-table .stock-print-index { width: 30px; }
.stock-print-table .stock-print-number { text-align: right; font-variant-numeric: tabular-nums; }
.stock-print-remark { margin-top: 16px; white-space: pre-wrap; overflow-wrap: anywhere; }
.stock-print-confirm, .stock-print-signatures { display: flex; flex-wrap: wrap; justify-content: space-between; gap: 16px; margin-top: 20px; break-inside: avoid; }
.stock-print-signatures > span { flex: 1; min-width: 0; overflow-wrap: anywhere; }
.stock-print-signatures { padding-top: 16px; border-top: 1px solid #87958f; }
</style>
