<template>
  <section>
    <section
      v-if="fields.length"
      :class="nested ? undefined : 'outsourcing-card outsourcing-detail-summary'"
    >
      <h2 v-if="!nested">单据信息</h2>
      <p v-if="!nested">仓库统一为默认仓库。供应商处的材料仅登记外协数量，不计入仓库现存；历史位置字段保留原记录。</p>
      <dl class="outsourcing-facts">
        <template v-for="field in fields" :key="field.key">
          <dt>{{ field.label }}</dt>
          <dd>{{ field.value }}</dd>
        </template>
      </dl>
    </section>
    <section
      v-for="group in groups"
      :key="group.key"
      class="outsourcing-detail-group"
    >
      <h3>{{ group.label }}</h3>
      <article
        v-for="(item, index) in group.items"
        :key="index"
        class="outsourcing-card outsourcing-detail-item"
      >
        <strong>{{ group.label }} · {{ index + 1 }}</strong>
        <OutsourcingDetail :record="item" nested />
      </article>
    </section>
  </section>
</template>
<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { computed } from 'vue'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { statusNames } from './useOutsourcingRegister'
const props = defineProps<{ record: object; nested?: boolean }>()
const labels: Record<string, string> = {
  orderItemId: '订单明细编号',
  sourceIssueItemId: '发料明细编号',
  outputReceiptItemId: '收货明细编号',
  returnOfItemId: '配对投入编号',
  cancelledQuantityBefore: '原取消数量',
  cancelledQuantityDelta: '本次取消数量',
  orderNo: '外协单号',
  issueNo: '发料单号',
  receiptNo: '收货单号',
  reconciliationNo: '对账单号',
  projectName: '项目',
  planApprovalNo: '计划名称',
  planName: '计划',
  vendorNameSnapshot: '供应商',
  vendorCodeSnapshot: '供应商编码',
  orderType: '外协类型',
  status: '状态',
  currency: '币种',
  plannedStartDate: '计划开始',
  plannedEndDate: '计划结束',
  releasedByName: '发布人',
  releasedAt: '发布时间',
  cancelReason: '取消原因',
  materialNameSnapshot: '物料',
  materialCodeSnapshot: '物料编码',
  specModelSnapshot: '规格',
  unitSnapshot: '单位',
  itemRole: '明细角色',
  itemType: '收货类型',
  plannedQuantity: '计划数量',
  quantity: '数量',
  cancelledQuantity: '取消数量',
  settlementQuantity: '结算数量',
  settlementBasis: '结算依据',
  taxIncludedUnitPrice: '含税单价',
  taxRate: '税率%',
  sourceWarehouseName: '来源位置（原记录）',
  sourceWarehouseCode: '来源位置编码（原记录）',
  targetWarehouseName: '去向位置（原记录）',
  targetWarehouseCode: '去向位置编码（原记录）',
  inventoryUnitCost: '库存单位成本',
  confirmedByName: '确认人',
  confirmedAt: '确认时间',
  confirmReason: '确认原因',
  reversedByName: '冲销人',
  reversedAt: '冲销时间',
  reverseReason: '冲销原因',
  serviceGrossAmount: '服务费含税',
  serviceNetAmount: '服务费不含税',
  serviceTaxAmount: '服务费税额',
  companyLossCost: '公司损耗成本',
  vendorLossDeduction: '供应商损耗扣款',
  adjustmentAmount: '调整金额',
  payableAmount: '应付金额',
  responsibility: '责任方',
  reason: '原因',
  chargeType: '费用类型',
  grossAmount: '含税金额',
  netAmount: '不含税金额',
  taxAmount: '税额',
  unitCost: '单位成本',
  amount: '金额',
  netIssuedQuantity: '净发料数量',
  netConsumedQuantity: '净消耗数量',
  netUnusedReturnQuantity: '余料退回数量',
  netRepairedReturnQuantity: '返修返回数量',
  companyLossQuantity: '公司损耗数量',
  vendorLossQuantity: '供应商损耗数量',
  direction: '方向',
  changeQty: '变动数量',
  unitPrice: '单价',
  costType: '成本类型',
  reverseFlag: '冲销标志',
  actionName: '操作',
  operatorUserName: '操作人',
  operateTime: '操作时间',
  allocatedInputQuantity: '分摊投入数量',
  allocatedInputCost: '分摊投入成本',
  outputQuantity: '产出数量',
  outputUnitCost: '产出单位成本',
  roundingRemainder: '舍入尾差',
  remark: '备注',
  createTime: '创建时间',
  updateTime: '更新时间',
}
const enums: Record<string, string> = {
  ...statusNames,
  PROCESSING: '外协加工',
  REPAIR: '外协返修',
  INPUT: '投入',
  OUTPUT: '产出',
  FIXED: '固定',
  PROCESSED_OUTPUT: '加工产出',
  REPAIRED_RETURN: '返修返回',
  INPUT_CONSUMPTION: '投入消耗',
  UNUSED_INPUT_RETURN: '余料退回',
  COMPANY: '公司',
  VENDOR: '供应商',
  SERVICE_FEE: '服务费',
  LOSS_DEDUCTION: '损耗扣款',
  OTHER_ADJUSTMENT: '其他调整',
  IN: '入库',
  OUT: '出库',
}
const groupNames: Record<string, string> = {
  cancelSnapshots: '取消数量快照',
  items: '单据明细',
  charges: '费用明细',
  losses: '损耗明细',
  inputQuantityFacts: '投入数量事实',
  consumptionMappings: '投入消耗映射',
  outputCostAllocations: '产出成本分摊',
  lossAllocations: '损耗分摊',
  stockLedgers: '库存流水',
  costLedgers: '成本流水',
  operationLogs: '操作记录',
}
const dateFields = new Set(['plannedStartDate', 'plannedEndDate'])
const timeFields = new Set([
  'releasedAt',
  'confirmedAt',
  'reversedAt',
  'operateTime',
  'createTime',
  'updateTime',
])
const fields = computed(() =>
  Object.entries(props.record)
    .filter(
      ([key, value]) =>
        labels[key] &&
        value !== undefined &&
        value !== null &&
        (dateFields.has(key) ||
          timeFields.has(key) ||
          (!Array.isArray(value) && typeof value !== 'object')),
    )
    .map(([key, value]) => ({
      key,
      label: labels[key],
      value: dateFields.has(key)
        ? formatDisplayDate(value)
        : timeFields.has(key)
          ? formatDisplayDateTime(value)
          : typeof value === 'boolean'
            ? value
              ? '是'
              : '否'
            : enums[String(value)] || (/(?:Quantity|Qty|Price|Rate|Cost|Amount|Remainder)$/.test(key) || key === 'quantity' || key === 'amount' || key === 'vendorLossDeduction' ? formatDisplayNumber(value) : String(value)) || '—',
    })),
)
const groups = computed(() =>
  Object.entries(props.record)
    .filter(
      ([key, value]) => groupNames[key] && Array.isArray(value) && value.length,
    )
    .map(([key, value]) => ({
      key,
      label: groupNames[key],
      items: value as object[],
    })),
)
</script>
