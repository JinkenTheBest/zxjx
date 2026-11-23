<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { getFreight, type Freight } from '@/api/freight'
import AttachmentEditor from '@/components/AttachmentEditor.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { formatDate } from '@/domain/businessDisplay'
import { effectiveAmount, formatTaxDetail, formatTaxTotal } from '@/domain/taxAmount'
import { normalizeLongId } from '@/domain/longId'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'

const freightId = ref(''), detail = ref<Freight>(), loading = ref(false), error = ref('')
const allowed = computed(() => decidePermission('project:freight:query'))
const directionLabel = (value: string) => value === 'INBOUND' ? '回厂' : value === 'OUTBOUND' ? '出厂' : value
const load = async () => { if (!await requireSession()) return; if (!freightId.value) { error.value='运费详情读取：缺少有效单号'; return }; if (allowed.value!=='allowed') { error.value='运费详情读取：当前账号没有查看权限'; return }; loading.value=true; error.value=''; try { detail.value=await getFreight(freightId.value) } catch(reason){ error.value=reason instanceof Error?reason.message:'运费详情读取：加载失败，请重试' } finally { loading.value=false } }
onLoad((query)=>{ freightId.value=normalizeLongId(query?.id)||''; void load() })
</script>

<template><view class="business-page freight-detail-page secondary-page"><PageHeader title="运费详情" eyebrow="FREIGHT DETAIL" back />
  <BusinessState v-if="allowed==='denied'" type="denied" title="无运费查看权限" :description="error" /><BusinessState v-else-if="loading" type="loading" title="运费详情加载中" /><BusinessState v-else-if="error&&!detail" type="error" title="运费详情加载失败" :description="error" @click="load" />
  <template v-if="detail"><view class="detail-hero zx-card"><text>运费记录 · 已提交</text><text class="data-value">运费单 {{ detail.id }}</text><text>已直接计入项目成本，仅供查看。</text></view>
    <view class="detail-card zx-card">
      <view class="detail-row"><text>运费单号</text><text>{{ detail.id }}</text></view>
      <view class="detail-row"><text>发生日期</text><text>{{ formatDate(detail.occurDate) }}</text></view>
      <view class="detail-row"><text>运费方向</text><text>{{ directionLabel(detail.direction) }}</text></view>
      <view class="detail-row"><text>含税运费总额</text><text>{{ formatTaxTotal(detail.totalAmount) }} 元</text></view>
      <view class="detail-row"><text>有效运费总额</text><text>{{ formatTaxTotal(effectiveAmount(detail.totalAmount, detail.effectiveTotalAmount)) }} 元</text></view>
      <view class="detail-row"><text>录入人</text><text>{{ detail.operatorName || detail.operatorUserId }}</text></view>
      <view class="detail-row"><text>录入时间</text><text>{{ formatDate(detail.createTime, true) }}</text></view>
      <view class="detail-row"><text>成本来源</text><text>运费分配</text></view>
    </view>
    <view class="section-heading"><text>项目承担明细</text><text>{{ detail.allocations.length }} 个项目</text></view>
    <view v-for="item in detail.allocations" :key="item.projectId" class="allocation-card zx-card">
      <view><text>项目编号</text><text class="data-value">{{ item.projectCode || '—' }}</text></view>
      <view><text>项目名称</text><text class="data-value">{{ item.projectName || '—' }}</text></view>
      <view class="allocation-amount"><text>有效承担金额</text><text class="data-value">{{ formatTaxDetail(effectiveAmount(item.allocatedAmount, item.netAllocatedAmount)) }}</text></view>
      <view class="allocation-tax-trace">
        <view><text>含税原值</text><text class="data-value">{{ formatTaxDetail(item.allocatedAmount) }}</text></view>
        <view><text>税率</text><text class="data-value">{{ formatTaxDetail(item.taxRate, '%') }}</text></view>
        <view><text>税后金额</text><text class="data-value">{{ formatTaxDetail(item.netAllocatedAmount) }}</text></view>
      </view>
    </view>
    <view class="section-heading"><text>凭据附件</text><text>{{ detail.attachmentUrls.length }} 个</text></view><view class="attachment-card zx-card"><AttachmentEditor :model-value="detail.attachmentUrls" disabled /></view><view class="readonly-note">该单据只读，不提供修改、作废或审批操作。</view>
  </template><view class="empty-gap" /></view></template>

<style scoped lang="scss">
.freight-detail-page{padding-bottom:60rpx}.detail-hero{display:flex;flex-direction:column;gap:8rpx;margin-top:18rpx;padding:28rpx;background:linear-gradient(135deg,#fff8e8,#edf9f5)}.detail-hero text:first-child{color:var(--zx-color-warning);font-size:18rpx;font-weight:850}.detail-hero .data-value{overflow:hidden;font-size:33rpx;text-overflow:ellipsis;white-space:nowrap}.detail-hero text:last-child{color:var(--zx-color-muted);font-size:21rpx}.detail-card{margin-top:18rpx;padding:8rpx 24rpx}.detail-row{padding:19rpx 0}.detail-row text:first-child{flex-basis:140rpx}.detail-row text:last-child{overflow:hidden;min-width:0;text-overflow:ellipsis;white-space:nowrap}.section-heading{display:flex;justify-content:space-between;margin:26rpx 2rpx 13rpx}.section-heading text:first-child{font-size:27rpx;font-weight:900}.section-heading text:last-child{color:var(--zx-color-muted);font-size:20rpx}.allocation-card{display:grid;grid-template-columns:1fr 1.2fr 1fr;gap:10rpx;margin-bottom:12rpx;padding:20rpx}.allocation-card view{display:flex;min-width:0;flex-direction:column;gap:7rpx}.allocation-card text{color:var(--zx-color-muted);font-size:19rpx}.allocation-card .data-value{overflow:hidden;font-size:22rpx;text-overflow:ellipsis;white-space:nowrap}.attachment-card{padding:20rpx}.readonly-note{margin-top:18rpx;padding:18rpx;border-radius:15rpx;background:#edf9f5;color:var(--zx-color-primary-dark);font-size:21rpx}
.allocation-card .allocation-amount .data-value{white-space:normal;overflow-wrap:anywhere}
.allocation-card .allocation-tax-trace{display:grid;grid-column:1 / -1;grid-template-columns:minmax(0,1fr) minmax(0,.8fr) minmax(0,1.25fr);gap:10rpx;margin-top:6rpx;padding-top:12rpx;border-top:1rpx solid var(--zx-color-border)}
.allocation-card .allocation-tax-trace .data-value{white-space:normal;overflow-wrap:anywhere}
</style>
