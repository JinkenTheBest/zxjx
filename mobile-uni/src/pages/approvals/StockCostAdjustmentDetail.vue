<script setup lang="ts">
import { ref } from 'vue'
import type { StockCostAdjustmentDetail } from '@/api/stockCostAdjustment'
import { formatDate } from '@/domain/businessDisplay'
import { formatTaxDetail } from '@/domain/taxAmount'
import StockCostImpactRequisition from './StockCostImpactRequisition.vue'

defineProps<{ detail: StockCostAdjustmentDetail }>()
const vouchersOpen = ref(false)
const impactsOpen = ref(false)
const factsOpen = ref(false)
const settlementOpen = ref(false)
const historyOpen = ref(false)
const expandedLogs = ref<string[]>([])
const toggleLog = (id: string) => { expandedLogs.value = expandedLogs.value.includes(id) ? expandedLogs.value.filter(value => value !== id) : [...expandedLogs.value, id] }
const recordedPrice = (value: unknown): string => typeof value === 'string' && /^\d+(?:\.\d+)?$/.test(value) ? value : '未记录'
const recordedVersion = (value: unknown): string => typeof value === 'number' && Number.isSafeInteger(value) && value >= 0 ? String(value) : typeof value === 'string' && /^\d+$/.test(value) ? value : '未记录'
</script>

<template>
  <view class="cost-detail">
    <view class="form-card zx-card">
      <text class="form-card__title">本次单价调整</text>
      <text class="cost-caption">{{ detail.materialName }} · {{ detail.warehouseName }}</text>
      <view class="cost-prices">
        <view><text>原入库单价（元）</text><text class="price-before">{{ detail.originalUnitPrice }}</text></view>
        <view><text>{{ detail.status === 'posted' ? '本次入账单价（元）' : '申请调整有效单价（元）' }}</text><text class="price-after">{{ detail.effectiveTargetUnitPrice }}</text></view>
      </view>
      <view class="cost-fact"><text>本次正式含税单价</text><text>{{ formatTaxDetail(detail.targetUnitPrice) }}</text></view>
      <view class="cost-fact"><text>本次税率</text><text>{{ formatTaxDetail(detail.taxRate, '%') }}</text></view>
      <view class="cost-fact"><text>本次税后单价</text><text>{{ formatTaxDetail(detail.netTargetUnitPrice) }}</text></view>
      <text class="cost-note">整批调整 {{ detail.inboundQty }} {{ detail.unit }} · 当前库存 {{ detail.currentRemainingQty }} {{ detail.unit }}</text>
      <text class="cost-caption">调整原因</text><text class="cost-reason">{{ detail.reason }}</text>
      <button class="cost-fold" @click="factsOpen = !factsOpen">单据资料与价格信息 <text>{{ factsOpen ? '收起 −' : '展开 ＋' }}</text></button>
      <view v-if="factsOpen">
      <view class="cost-fact"><text>原入库单号</text><text>{{ detail.sourceDocumentNo }}</text></view>
      <view class="cost-fact"><text>仓库</text><text>{{ detail.warehouseName }}</text></view>
      <view class="cost-fact"><text>物料名称</text><text>{{ detail.materialName }}</text></view>
      <view class="cost-fact"><text>规格型号 / 单位</text><text>{{ detail.specModel || '未填写' }} / {{ detail.unit || '未填写' }}</text></view>
      <view class="cost-fact"><text>原入库 / 调整数量</text><text>{{ detail.inboundQty }} {{ detail.unit }}</text></view>
      <view class="cost-fact"><text>当前库存数量</text><text>{{ detail.currentRemainingQty }} {{ detail.unit }}</text></view>
      <view class="cost-fact"><text>当前有效单价</text><text :class="detail.currentPriceVersion > 0 ? 'price-after' : 'price-before'">{{ detail.currentUnitPrice }} 元</text></view>
      <view class="cost-fact"><text>当前含税单价</text><text>{{ formatTaxDetail(detail.currentGrossUnitPrice) }}</text></view>
      <view class="cost-fact"><text>当前税率</text><text>{{ formatTaxDetail(detail.currentTaxRate, '%') }}</text></view>
      <view class="cost-fact"><text>当前税后单价</text><text>{{ formatTaxDetail(detail.currentNetUnitPrice) }}</text></view>
      <view class="cost-fact"><text>当前价格版本</text><text>{{ detail.currentPriceVersion }}</text></view>
      <text class="cost-note">整批调价，原入库及领用数量保持不变。</text>
      </view>
    </view>
    <view v-if="detail.impactPreview" class="form-card zx-card">
      <view class="cost-section-head"><text class="form-card__title">关联领料</text><text>{{ detail.impactPreview.impacts.length }} 张</text></view>
      <text class="cost-note">预计成本影响 · 尚未生效</text>
      <view class="cost-inventory">
        <view><text>剩余库存原金额 / 元</text><text class="price-before">{{ detail.impactPreview.beforeInventoryAmount }}</text></view>
        <view><text>预计库存金额 / 元</text><text class="price-after">{{ detail.impactPreview.afterInventoryAmount }}</text></view>
        <view><text>预计库存差额 / 元</text><text>{{ detail.impactPreview.inventoryDifferenceAmount }}</text></view>
      </view>
      <StockCostImpactRequisition v-for="impact in detail.impactPreview.impacts" :key="impact.requisitionId" :impact="impact" :estimated="true" />
      <text v-if="!detail.impactPreview.impacts.length" class="cost-note">本批次暂无关联的已出库领料；剩余库存金额影响见上方。</text>
      <text class="cost-note">本次调价批次高亮，原价蓝色、新价红色；灰色批次未调整。财务入账时重新校验。</text>
    </view>
    <view class="form-card zx-card">
      <button class="cost-fold" @click="settlementOpen = !settlementOpen">核对与入账信息 <text>{{ settlementOpen ? '收起 −' : '展开 ＋' }}</text></button>
      <view v-if="settlementOpen">
      <view class="cost-fact"><text>办理阶段</text><text>{{ detail.statusName }}</text></view>
      <view class="cost-fact"><text>核对轮次</text><text>{{ detail.checkRound }}</text></view>
      <view v-if="detail.checkedUnitPrice !== null" class="cost-fact"><text>核对单价</text><text>{{ detail.checkedUnitPrice }} 元</text></view>
      <view v-if="detail.checkedUnitPrice !== null" class="cost-fact"><text>核对时价税</text><text>含税 {{ formatTaxDetail(detail.checkedGrossUnitPrice) }} · 税率 {{ formatTaxDetail(detail.checkedTaxRate, '%') }} · 税后 {{ formatTaxDetail(detail.checkedNetUnitPrice) }}</text></view>
      <view v-if="detail.checkerName" class="cost-fact"><text>仓库核对人</text><text>{{ detail.checkerName }}</text></view>
      <view v-if="detail.checkTime" class="cost-fact"><text>核对时间</text><text>{{ formatDate(detail.checkTime, true) }}</text></view>
      <template v-if="detail.status === 'posted'">
        <view class="cost-fact"><text>调整前单价</text><text class="price-before">{{ detail.beforeUnitPrice ?? '未记录' }} 元</text></view>
        <view class="cost-fact"><text>调整前价税</text><text>含税 {{ formatTaxDetail(detail.beforeGrossUnitPrice) }} · 税率 {{ formatTaxDetail(detail.beforeTaxRate, '%') }} · 税后 {{ formatTaxDetail(detail.beforeNetUnitPrice) }}</text></view>
        <view class="cost-fact"><text>调整前 / 后金额</text><text>{{ detail.beforeAmount ?? '未记录' }} / {{ detail.afterAmount ?? '未记录' }} 元</text></view>
        <view class="cost-fact"><text>差异金额</text><text>{{ detail.differenceAmount ?? '未记录' }} 元</text></view>
        <view class="cost-fact"><text>入账时库存数量</text><text>{{ detail.remainingQty ?? '未记录' }}</text></view>
        <view class="cost-fact"><text>库存调整前 / 后金额</text><text>{{ detail.beforeRemainingAmount ?? '未记录' }} / {{ detail.afterRemainingAmount ?? '未记录' }} 元</text></view>
        <view class="cost-fact"><text>审核人</text><text>{{ detail.financeName || '未记录' }}</text></view>
        <view class="cost-fact"><text>审核入账时间</text><text>{{ formatDate(detail.financeTime, true) }}</text></view>
      </template>
      <text v-else class="cost-note">尚未入账，实际调整金额在财务审核入账后显示。</text>
      </view>
    </view>
    <view v-if="detail.vouchers.length || detail.impacts.length" class="form-card zx-card">
      <text class="form-card__title">成本调整结果</text>
      <button v-if="detail.vouchers.length" class="cost-expand" @click="vouchersOpen = !vouchersOpen">{{ vouchersOpen ? '收起' : '查看' }}计价记录（{{ detail.vouchers.length }}）</button>
      <template v-if="vouchersOpen"><view v-for="voucher in detail.vouchers" :key="voucher.id" class="cost-record">
        <text class="cost-caption">{{ voucher.voucherType === 'RED' ? '红字冲销' : '蓝字入账' }} · {{ voucher.voucherNo }}</text>
        <text>数量 {{ voucher.quantity }} · 有效单价 {{ voucher.unitPrice }} 元</text><text>有效金额 {{ voucher.amount }} 元</text>
        <text>含税单价 {{ formatTaxDetail(voucher.grossUnitPrice) }}</text>
        <text>税率 {{ formatTaxDetail(voucher.taxRate, '%') }}</text>
        <text>税后单价 {{ formatTaxDetail(voucher.netUnitPrice) }} · 税后金额 {{ formatTaxDetail(voucher.netAmount) }}</text>
      </view></template>
      <button v-if="detail.impacts.length" class="cost-expand" @click="impactsOpen = !impactsOpen">{{ impactsOpen ? '收起' : '查看' }}领料成本影响（{{ detail.impacts.length }}）</button>
      <template v-if="impactsOpen"><StockCostImpactRequisition v-for="impact in detail.impacts" :key="impact.id" :impact="impact" :estimated="false" /></template>
    </view>
    <view v-if="detail.logs.length" class="form-card zx-card">
      <button class="cost-fold" @click="historyOpen = !historyOpen">操作记录（{{ detail.logs.length }}）<text>{{ historyOpen ? '收起 −' : '展开 ＋' }}</text></button>
      <view v-if="historyOpen">
      <view v-for="log in detail.logs" :key="log.id" class="cost-log">
        <text class="cost-caption">{{ log.actionName }}</text><text class="cost-note">{{ log.operatorName || '未记录人员' }} · {{ formatDate(log.operateTime, true) }}</text>
        <button class="cost-expand" @click="toggleLog(log.id)">{{ expandedLogs.includes(log.id) ? '收起明细' : '查看明细' }}</button>
        <view v-if="expandedLogs.includes(log.id)" class="cost-record">
          <text v-if="log.afterSnapshot.targetUnitPrice !== log.beforeSnapshot.targetUnitPrice">正式单价：<text class="price-before">{{ recordedPrice(log.beforeSnapshot.targetUnitPrice ?? log.afterSnapshot.originalUnitPrice) }}</text> → <text class="price-after">{{ recordedPrice(log.afterSnapshot.targetUnitPrice) }}</text> 元</text>
          <text v-if="typeof log.afterSnapshot.decisionReason === 'string' && log.afterSnapshot.decisionReason" class="cost-reason">处理说明：{{ log.afterSnapshot.decisionReason }}</text>
          <text v-if="log.afterSnapshot.checkRound != null">核对轮次：{{ recordedVersion(log.afterSnapshot.checkRound) }}</text>
          <text v-if="log.afterSnapshot.checkedUnitPrice != null">核对单价：{{ recordedPrice(log.afterSnapshot.checkedUnitPrice) }} 元</text>
          <text v-if="log.afterSnapshot.checkedPriceVersion != null">核对价格版本：{{ recordedVersion(log.afterSnapshot.checkedPriceVersion) }}</text>
          <text v-if="log.afterSnapshot.latestUnitPrice != null">最新核对依据单价：{{ recordedPrice(log.afterSnapshot.latestUnitPrice) }} 元</text>
          <text v-if="log.afterSnapshot.latestPriceVersion != null">最新价格版本：{{ recordedVersion(log.afterSnapshot.latestPriceVersion) }}</text>
          <text class="cost-reason">{{ log.reason || '无备注' }}</text>
        </view>
      </view>
      </view>
    </view>
  </view>
</template>

<style scoped>
.cost-fold{display:flex;align-items:center;justify-content:space-between;gap:16rpx;min-height:88rpx;margin:8rpx 0 0;padding:12rpx 0;border-top:1rpx solid var(--zx-color-border);border-radius:0;background:transparent;color:var(--zx-color-title);font-size:26rpx;font-weight:600;text-align:left;line-height:1.5}.cost-fold::after{border:none}.cost-fold>text{flex-shrink:0;color:var(--zx-color-primary-dark);font-size:23rpx}.cost-section-head{display:flex;align-items:center;justify-content:space-between;gap:16rpx}.cost-section-head>text:last-child{padding:8rpx 16rpx;background:var(--zx-color-primary-soft);border-radius:10rpx;color:var(--zx-color-primary-dark);font-size:24rpx}.cost-inventory{display:flex;flex-direction:column;gap:18rpx;margin:22rpx 0;padding:24rpx;background:var(--zx-color-surface-muted,#f9fbfc);border-radius:14rpx}.cost-inventory>view{display:flex;align-items:baseline;justify-content:space-between;gap:20rpx}.cost-inventory>view>text:first-child{flex:0 0 44%;font-size:23rpx;color:var(--zx-color-muted)}.cost-inventory>view>text:last-child{min-width:0;text-align:right;overflow-wrap:anywhere;font-size:28rpx;font-weight:700}.cost-related{border:1rpx solid var(--zx-color-border);border-radius:14rpx;background:var(--zx-color-surface);padding:24rpx}
.cost-detail{display:flex;min-width:0;flex-direction:column;gap:24rpx}.cost-fact{display:flex;justify-content:space-between;gap:24rpx;padding:18rpx 0;border-bottom:1rpx solid var(--zx-color-border);font-size:24rpx;line-height:1.6}.cost-fact>text:first-child{flex:0 0 36%;color:var(--zx-color-muted)}.cost-fact>text:last-child{min-width:0;text-align:right;overflow-wrap:anywhere;color:var(--zx-color-title)}.cost-prices{display:grid;grid-template-columns:minmax(0,1fr) minmax(0,1fr);gap:16rpx;margin:20rpx 0;padding:22rpx 16rpx;background:var(--zx-color-surface-muted,#f9fbfc);border-radius:14rpx}.cost-prices>view{display:flex;min-width:0;flex-direction:column;gap:14rpx;font-size:23rpx;color:var(--zx-color-muted)}.cost-prices>view>text:last-child{font-size:28rpx;font-weight:700;overflow-wrap:anywhere}.cost-detail .price-before{color:#2878e8}.cost-detail .price-after{color:#d83333}.cost-caption{display:block;margin-top:18rpx;font-size:26rpx;font-weight:600;color:var(--zx-color-title);overflow-wrap:anywhere}.cost-reason{display:block;margin-top:12rpx;font-size:24rpx;line-height:1.7;white-space:pre-wrap;overflow-wrap:anywhere}.cost-note{display:block;margin-top:12rpx;font-size:22rpx;color:var(--zx-color-muted);line-height:1.6}.cost-expand{margin:16rpx 0 0;padding:0 20rpx;min-height:80rpx;line-height:80rpx;border:1rpx solid var(--zx-color-border);border-radius:12rpx;background:var(--zx-color-primary-soft);color:var(--zx-color-primary-dark);font-size:24rpx}.cost-expand::after{border:none}.cost-record{display:flex;flex-direction:column;gap:10rpx;margin-top:14rpx;padding:18rpx;background:var(--zx-color-surface-muted,#f9fbfc);font-size:23rpx;line-height:1.6;overflow-wrap:anywhere}.cost-log{margin-left:8rpx;padding:0 0 20rpx 24rpx;border-left:2rpx solid var(--zx-color-border)}.cost-log:last-child{padding-bottom:0}
</style>
