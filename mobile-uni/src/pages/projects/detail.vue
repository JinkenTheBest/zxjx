<script setup lang="ts">
import { onLoad } from '@dcloudio/uni-app'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { formatDate, formatNumber } from '@/domain/businessDisplay'
import { normalizeLongId } from '@/domain/longId'
import { effectiveAmount, formatTaxDetail, formatTaxTotal } from '@/domain/taxAmount'
import { useBusinessDetail } from '@/platform/useBusinessDetail'
import { computed } from 'vue'
import { getProject, getRepairLaborPage, getRepairLaborSummary, type RepairLaborSummary, type RepairLaborRow } from '@/api/projectProcess'
import ProcessProgress from '@/components/ProcessProgress.vue'
import { decidePermission } from '@/platform/permissions'
import { navigateTo } from '@/platform/navigation'
import { displayProfitRate } from '../dashboard/dashboardPresentation'
const can = (permission: string) => decidePermission(permission) === 'allowed'
const { id, detail, loading, error, load } = useBusinessDetail('项目详情读取', () => 'project:base:query', async value => {
  const project = await getProject(value)
  let repairSummary: RepairLaborSummary | undefined
  let repairRows: RepairLaborRow[] = []
  let repairError = ''
  if (project.projectType === 'REPAIR') {
    try {
      const [summary, records] = await Promise.all([getRepairLaborSummary(value), getRepairLaborPage(value)])
      repairSummary = summary; repairRows = records.list
    } catch (cause) { repairError = cause instanceof Error ? cause.message : '维修普通工费读取：加载失败' }
  }
  return { ...project, repairSummary, repairRows, repairError }
})
const repairSummary = computed(() => detail.value?.repairSummary)
const repairRows = computed(() => detail.value?.repairRows || [])
const repairError = computed(() => detail.value?.repairError || '')
const effectiveIncome = computed(() => detail.value?.effectiveContractAmount ?? effectiveAmount(detail.value?.contractAmountText ?? detail.value?.contractAmount, detail.value?.netAmount))
onLoad(query => { id.value = normalizeLongId(query?.id || query?.projectId) || '' })
const statuses: Record<string, string> = { opened: '已开单', technical_preparing: '技术准备中', technical_confirmed: '技术已确认', pending_dispatch: '待分派', dispatched: '已分派', producing: '生产中', pending_acceptance: '待验收', reworking: '返修中', pending_inbound: '待入库', partial_inbound: '部分入库', pending_outbound: '待发货', partial_outbound: '部分发货', delivered: '已发货', warranty: '售后/质保中', completed: '已完成', cancelled: '已取消', voided: '已作废' }
</script>
<template>
  <view class="business-page secondary-page">
    <PageHeader title="项目详情" back />
    <BusinessState v-if="loading" type="loading" title="正在读取项目详情" />
    <BusinessState v-else-if="error" type="error" title="项目详情加载失败" :description="error" @click="load" />
    <template v-else-if="detail">

      
      <view class="business-card process-detail-summary"><view class="business-card__head"><view class="business-card__copy"><text class="business-card__title">{{ detail.projectName }}</text><text class="business-card__sub">{{ detail.projectCode }} · {{ detail.customerName || '客户信息暂缺' }}</text></view><text class="business-status">{{ statuses[detail.status] || detail.status }}</text></view></view>
      <ProcessProgress :value="detail.acceptanceProgressPercent" label="验收进度" summary />
      <view class="process-detail-section"><text class="detail-section-title">项目与产品</text><view class="detail-list zx-card"><view v-for="item in [['项目类型',detail.projectType==='PROCESS'?'制作':'维修'],['产品',detail.productName||'—'],['规格型号',detail.specModel||'—'],['产品数量',`${formatNumber(detail.productQty)} ${detail.productUnit||''}`]]" :key="String(item[0])" class="detail-row"><text>{{ item[0] }}</text><text>{{ item[1] }}</text></view></view></view>
      <view class="process-detail-section"><text class="detail-section-title">执行安排</text><view class="detail-list zx-card"><view v-for="item in [['负责人',detail.ownerUserName||'未分配'],['部门',detail.ownerDeptName||'未分配'],['回厂日期',formatDate(detail.returnToFactoryDate)],['开工日期',formatDate(detail.startDate)],['计划完工',formatDate(detail.planFinishDate)],['完工日期',formatDate(detail.finishDate)]]" :key="String(item[0])" class="detail-row"><text>{{ item[0] }}</text><text>{{ item[1] }}</text></view></view></view>
      <view v-if="can('project:cost-ledger:query')" class="business-actions"><button @click="navigateTo(`/pages/cost-ledger/index?projectId=${detail.id}`)">查看成本来源明细</button></view>
      <view class="process-detail-section">
        <text class="detail-section-title">验收与财务</text>
        <view class="detail-list zx-card">
          <view v-for="item in [
            ['验收合格', formatNumber(detail.acceptedQualifiedQty)],
            ['项目有效金额', formatTaxDetail(effectiveIncome)],
            ['含税项目金额', formatTaxDetail(detail.contractAmountText ?? detail.contractAmount)],
            ['项目金额税率', formatTaxDetail(detail.taxRate, '%')],
            ['税后项目金额', formatTaxDetail(detail.netAmount)],
            ['总成本', formatTaxTotal(detail.totalCostAmount)],
            ['项目利润', formatTaxTotal(detail.profitAmount)],
            ['毛利率', displayProfitRate(detail.profitRate)]
          ]" :key="item[0]" class="detail-row"><text>{{ item[0] }}</text><text>{{ item[1] }}</text></view>
        </view>
      </view>
      <view class="process-detail-section"><text class="detail-section-title">备注</text><view class="detail-list zx-card"><view v-for="item in [['备注',detail.remark||'—']]" :key="String(item[0])" class="detail-row"><text>{{ item[0] }}</text><text>{{ item[1] }}</text></view></view></view>
      <view v-if="detail.projectType === 'REPAIR'" class="form-card zx-card"><view class="business-card__head"><text class="form-card__title">维修普通工费</text></view>
        <BusinessState v-if="repairError" type="error" title="工费读取失败" :description="repairError" @click="load" />
        <template v-else>
          <view class="repair-labor-summary">
            <view><text class="repair-labor-label">普通工费累计</text><text class="repair-labor-total">{{ formatTaxTotal(repairSummary?.totalAmount) }} 元</text></view>
            <view><text class="repair-labor-label">录入状态</text><text class="repair-labor-status">{{ repairSummary?.locked ? '已锁定' : '可继续录入' }}</text></view>
          </view>
          <text class="repair-labor-note">{{ repairSummary?.locked ? (repairSummary.lockReason || '首次验收已提交，普通工费已锁定。') : '费用日期只允许今天及以后；返工工费单独登记。' }}</text>
          <view class="repair-labor-records">
            <view v-for="row in repairRows" :key="row.id" class="repair-labor-record">
              <view class="repair-labor-record__amount"><text class="repair-labor-label">有效工费</text><text>{{ formatTaxDetail(effectiveAmount(row.amount, row.netAmount)) }}</text></view>
              <view class="repair-labor-record__fields">
                <view><text>含税工费</text><text>{{ formatTaxDetail(row.amount) }}</text></view>
                <view><text>税率</text><text>{{ formatTaxDetail(row.taxRate, '%') }}</text></view>
                <view><text>税后工费</text><text>{{ formatTaxDetail(row.netAmount) }}</text></view>
                <view><text>费用日期</text><text>{{ formatDate(row.feeDate) }}</text></view>
                <view><text>部门</text><text>{{ row.ownerDeptName || (row.ownerDeptId ? '名称不可用' : '历史未记录') }}</text></view>
                <view><text>负责人</text><text>{{ row.ownerUserName || (row.ownerUserId ? '名称不可用' : '历史未记录') }}</text></view>
                <view><text>录入人</text><text>{{ row.operatorName || '名称不可用' }}</text></view>
                <view><text>录入时间</text><text>{{ formatDate(row.createTime,true) }}</text></view>
              </view>
            </view>
          </view>
        </template>
      </view>

    </template>
    <view class="empty-gap" />
  </view>
</template>

<style scoped>
.repair-labor-summary{display:grid;grid-template-columns:minmax(0,1.4fr) minmax(0,1fr);gap:24rpx;padding:24rpx 0}
.repair-labor-summary>view{display:flex;min-width:0;flex-direction:column;align-items:flex-start;gap:12rpx}
.repair-labor-label{color:var(--zx-color-muted);font-size:24rpx;line-height:1.5}
.repair-labor-total{color:var(--zx-color-title);font-size:34rpx;font-weight:700;line-height:1.4;overflow-wrap:anywhere}
.repair-labor-status{padding:6rpx 14rpx;border-radius:10rpx;background:var(--zx-color-primary-soft);color:var(--zx-color-primary-dark);font-size:24rpx;line-height:1.5}
.repair-labor-note{display:block;padding:20rpx;border-radius:12rpx;background:var(--zx-color-canvas,#f5f7fa);color:var(--zx-color-muted);font-size:24rpx;line-height:1.7}
.repair-labor-records{display:flex;flex-direction:column;gap:20rpx;margin-top:24rpx}
.repair-labor-record{min-width:0;padding:24rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx}
.repair-labor-record__amount{display:flex;align-items:baseline;justify-content:space-between;flex-wrap:wrap;gap:12rpx 20rpx;padding-bottom:20rpx;border-bottom:1rpx solid var(--zx-color-border)}
.repair-labor-record__amount>text:last-child{min-width:0;color:var(--zx-color-title);font-size:32rpx;font-weight:700;line-height:1.4;overflow-wrap:anywhere}
.repair-labor-record__fields{display:flex;flex-direction:column;gap:18rpx;padding-top:20rpx}
.repair-labor-record__fields>view{display:grid;grid-template-columns:120rpx minmax(0,1fr);gap:20rpx;align-items:start;line-height:1.6}
.repair-labor-record__fields text:first-child{color:var(--zx-color-muted);font-size:24rpx}
.repair-labor-record__fields text:last-child{min-width:0;color:var(--zx-color-title);font-size:26rpx;overflow-wrap:anywhere;text-align:left}
</style>
