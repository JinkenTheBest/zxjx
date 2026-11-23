<script setup lang="ts">
import BusinessDatePicker from '@/components/BusinessDatePicker.vue'
import { computed, onBeforeUnmount, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { createOutsourcing, updateOutsourcing, getOrderOptions, getOutsourcingDetail, getPlanOptions, getProjectProduct, getReconciliationOrderContext, getVendorOptions, type OutsourcingRow, type OutsourcingType, type ReconciliationOrderContext } from '@/api/outsourcing'
import { getProjectOptions } from '@/api/projectProcess'
import BusinessPicker from '@/components/BusinessPicker.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import TaxAmountFields from '@/components/TaxAmountFields.vue'
import ReconciliationPicker from './ReconciliationPicker.vue'
import ReconciliationReceiptTrace from './ReconciliationReceiptTrace.vue'
import { createRequestId, formatDate } from '@/domain/businessDisplay'
import { emptyOutsourcingForm, emptyRepairLine, hydrateOutsourcingForm, repairLinesFromOrder, buildOutsourcingPayload, type RepairLine } from '@/domain/outsourcingForm'
import { outsourcingActions, outsourcingUpdatePayload } from '@/domain/outsourcingActions'
import { normalizeLongId } from '@/domain/longId'
import { isSavedTaxRateLocked } from '@/domain/taxAmount'
import { navigateBack } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'

const type = ref<OutsourcingType>('order')
const editId = ref('')
const loading = ref(true), saving = ref(false), ready = ref(false), selecting = ref(false), error = ref('')
const projectOptions = ref<Array<{label:string;value:string}>>([]), vendorOptions = ref<Array<{label:string;value:string}>>([]), orderOptions = ref<Array<{label:string;value:string}>>([]), planOptions = ref<Array<{label:string;value:string}>>([])
const product = ref<{productName?:string;productQty:string;productUnit?:string}>()
const lines = ref<RepairLine[]>([])
const form = ref(emptyOutsourcingForm())
const reconciliationProjectLabel = ref(''), reconciliationOrderLabel = ref('')
const orderContext = ref<ReconciliationOrderContext>(), orderContextError = ref('')
const legacyReconciliation = ref(false)
const finalTaxRateLocked = ref(false)
const titles: Record<OutsourcingType,string> = { vendor:'外协供应商', order:'外协维修订单', issue:'虚拟发出', receipt:'维修返回', reconciliation:'外协对账' }
const title = computed(()=>`${editId.value?'编辑':'新建'}${titles[type.value]}`)
const allowed = (p:string) => decidePermission(p)==='allowed'
const orderStatusLabels: Record<string, string> = {
  DRAFT: '草稿', RELEASED: '已发布', IN_PROGRESS: '进行中', PARTIALLY_RECEIVED: '部分返回',
  PENDING_RECONCILIATION: '待对账', RECONCILED: '已对账', CANCELLED: '已取消'
}
let original: OutsourcingRow | undefined
let requestId = createRequestId('uni-outsourcing-save'), lastPayload = '', selectionVersion = 0
const keepOption = (options:Array<{label:string;value:string}>,value:string,label?:string) => {if(value&&!options.some(x=>x.value===value))options.push({value,label:label||'当前关联记录'})}
const loadProduct = async(value:string|number) => {
  const version=++selectionVersion
  form.value.projectId=String(value);form.value.planApprovalId='';planOptions.value=[];product.value=undefined;error.value='';selecting.value=true
  try {
    const [result,plans]=await Promise.all([getProjectProduct(String(value)),getPlanOptions(String(value))])
    if(version!==selectionVersion)return
    product.value=result;planOptions.value=plans;lines.value=[{...emptyRepairLine(),quantity:String(result.productQty)}]
  } catch(reason){if(version===selectionVersion)error.value=reason instanceof Error?reason.message:'外协项目产品读取：失败，请重试'}
  finally{if(version===selectionVersion)selecting.value=false}
}
const loadOrder = async(value:string|number) => {
  const version=++selectionVersion
  form.value.orderId=String(value);lines.value=[];error.value='';selecting.value=true
  try {
    const order=await getOutsourcingDetail('order',String(value))
    if(version!==selectionVersion)return
    if(order.virtualFlow!==true)throw new Error('外协单据选择：历史加工单只读，不能办理新业务')
    lines.value=repairLinesFromOrder(order)
  }catch(reason){if(version===selectionVersion)error.value=reason instanceof Error?reason.message:'外协订单读取：失败，请重试'}
  finally{if(version===selectionVersion)selecting.value=false}
}
const selectReconciliationProject = ({ value, label }: { value: string; label: string }) => {
  if (value === form.value.projectId) return
  selectionVersion++
  selecting.value = false
  form.value.projectId = value
  form.value.orderId = ''
  reconciliationProjectLabel.value = label
  reconciliationOrderLabel.value = ''
  orderContext.value = undefined
  orderContextError.value = ''; error.value = ''
}
const loadReconciliationContext = async () => {
  const { orderId, projectId } = form.value
  if (!orderId) return
  const version = ++selectionVersion
  orderContext.value = undefined
  orderContextError.value = ''; selecting.value = true
  try {
    const context = await getReconciliationOrderContext(orderId)
    if (version !== selectionVersion) return
    if (context.order.id !== orderId || (projectId && context.order.projectId !== projectId)) {
      throw new Error('外协对账订单读取：返回单据与已选项目或订单不匹配')
    }
    orderContext.value = context
    reconciliationOrderLabel.value = context.order.orderNo || reconciliationOrderLabel.value
    reconciliationProjectLabel.value = context.order.projectName || reconciliationProjectLabel.value
  } catch (reason) {
    if (version === selectionVersion) orderContextError.value = reason instanceof Error ? reason.message : '外协对账订单及收货读取：失败，请重试'
  } finally {
    if (version === selectionVersion) selecting.value = false
  }
}
const selectReconciliationOrder = ({ value, label }: { value: string; label: string }) => {
  form.value.orderId = value
  reconciliationOrderLabel.value = label
  error.value = ''
  void loadReconciliationContext()
}
const load = async()=>{
  if(!await requireSession())return
  loading.value=true;ready.value=false;error.value=''
  try {
    if(!allowed(`project:outsourcing-${type.value}:${editId.value?'update':'create'}`))throw new Error(`${title.value}：当前账号没有操作权限`)
    if(editId.value){
      original=await getOutsourcingDetail(type.value,editId.value)
      if(!outsourcingActions(type.value,original,allowed).includes('update'))throw new Error('外协编辑：历史单据只读或当前状态不可编辑，请返回刷新')
      form.value=hydrateOutsourcingForm(original)
    }
    if(type.value==='order'){
      const [projects,vendors]=await Promise.all([getProjectOptions(),getVendorOptions()])
      projectOptions.value=projects.map(x=>({label:x.name,value:x.id}));vendorOptions.value=vendors
      if(original){
        const [snapshot,plans]=await Promise.all([getProjectProduct(form.value.projectId),getPlanOptions(form.value.projectId)])
        product.value=snapshot;planOptions.value=plans;lines.value=repairLinesFromOrder(original)
        keepOption(projectOptions.value,form.value.projectId,original.projectName)
        keepOption(vendorOptions.value,form.value.vendorId,original.vendorNameSnapshot)
        keepOption(planOptions.value,form.value.planApprovalId,original.planApprovalNo)
      }
    }else if(type.value==='reconciliation'){
      if(original){
        legacyReconciliation.value=original.finalPayableAmount==null
        finalTaxRateLocked.value=isSavedTaxRateLocked(original.finalTaxRate)
        reconciliationProjectLabel.value=original.projectName||'当前关联项目'
        reconciliationOrderLabel.value=original.orderNo||'当前关联外协订单'
        void loadReconciliationContext()
      }
    }else if(type.value!=='vendor'){
      if(original){
        const order=await getOutsourcingDetail('order',form.value.orderId)
        if(order.virtualFlow!==true)throw new Error('外协编辑：关联历史订单只读')
        orderOptions.value=[{value:order.id,label:`${order.orderNo||'外协订单'} · ${order.projectName||'项目'}`}]
        lines.value=repairLinesFromOrder(order,original)
      }else orderOptions.value=await getOrderOptions()
    }
    ready.value=true
  }catch(reason){error.value=reason instanceof Error?reason.message:`${title.value}：加载失败，请重试`}
  finally{loading.value=false}
}
const save=async()=>{
  if(saving.value||!ready.value||selecting.value)return
  error.value='';saving.value=true
  try{
    if(!allowed(`project:outsourcing-${type.value}:${editId.value?'update':'create'}`))throw new Error('外协保存：当前账号没有操作权限')
    if(original&&!outsourcingActions(type.value,original,allowed).includes('update'))throw new Error('外协保存：当前单据不可编辑')
    const data=buildOutsourcingPayload(type.value,form.value,lines.value,requestId,product.value?.productQty,!!editId.value,legacyReconciliation.value)
    const fingerprint=JSON.stringify({...data,requestId:undefined})
    if(lastPayload&&lastPayload!==fingerprint)requestId=createRequestId('uni-outsourcing-save')
    lastPayload=fingerprint
    if('requestId' in data)data.requestId=requestId
    if(editId.value)await updateOutsourcing(type.value,outsourcingUpdatePayload(type.value,editId.value,data))
    else if(!normalizeLongId(await createOutsourcing(type.value,data)))throw new Error(`${title.value}：服务未返回有效编号`)
    ready.value=false
    uni.showToast({title:editId.value?'保存成功':'创建成功',icon:'success'})
    await navigateBack()
  }catch(reason){error.value=reason instanceof Error?reason.message:`${title.value}：提交失败，请重试`}
  finally{saving.value=false}
}
onLoad(query=>{const value=String(query?.type||'order');if(value in titles)type.value=value as OutsourcingType;editId.value=String(query?.id||'');void load()})
onBeforeUnmount(() => { selectionVersion++ })
</script>

<template><view class="business-page secondary-page"><PageHeader :title="title" eyebrow="外协维修" back/><BusinessState v-if="loading" type="loading" :title="`正在准备${title}`"/><template v-else><view v-if="ready" class="form-card zx-card"><text class="form-card__title">基本信息</text>
  <template v-if="type==='vendor'"><label class="form-field"><text>供应商编码 *</text><input v-model="form.vendorCode"/></label><label class="form-field"><text>供应商名称 *</text><input v-model="form.vendorName"/></label><label class="form-field"><text>联系人</text><input v-model="form.contactName"/></label><label class="form-field"><text>联系电话</text><input v-model="form.contactPhone"/></label><label class="form-field"><text>税号</text><input v-model="form.taxNumber"/></label></template>
  <template v-else-if="type==='order'"><view class="rule-note">新建固定为外协维修；产品来自项目，可以没有名称，但必须有项目数量。</view><label class="form-field"><text>外协单号 *</text><input v-model="form.orderNo"/></label><label class="form-field"><text>项目 *</text><BusinessPicker :model-value="form.projectId" :options="projectOptions" @update:model-value="loadProduct"/></label><view v-if="product" class="product-card"><text>{{ product.productName||'产品未命名' }}</text><text>项目数量 {{ product.productQty }} {{ product.productUnit||'' }}</text></view><label class="form-field"><text>外协计划 *</text><BusinessPicker v-model="form.planApprovalId" :options="planOptions"/></label><label class="form-field"><text>供应商 *</text><BusinessPicker v-model="form.vendorId" :options="vendorOptions"/></label><label class="form-field"><text>计划开始</text><BusinessDatePicker :value="form.plannedStartDate" @change="form.plannedStartDate=String($event.detail.value)"><view class="picker-like">{{ form.plannedStartDate||'请选择' }}</view></BusinessDatePicker></label><label class="form-field"><text>计划结束</text><BusinessDatePicker :value="form.plannedEndDate" @change="form.plannedEndDate=String($event.detail.value)"><view class="picker-like">{{ form.plannedEndDate||'请选择' }}</view></BusinessDatePicker></label></template>
  <template v-else-if="type==='reconciliation'">
    <view class="form-field">
      <text>项目 *</text>
      <ReconciliationPicker :model-value="form.projectId" :selected-label="reconciliationProjectLabel"
        :disabled="!!editId || saving" @select="selectReconciliationProject" />
    </view>
    <view class="form-field">
      <text>外协维修订单 *</text>
      <ReconciliationPicker :model-value="form.orderId" :selected-label="reconciliationOrderLabel"
        :project-id="form.projectId" :disabled="!!editId || saving" @select="selectReconciliationOrder" />
    </view>
    <view v-if="orderContext" class="detail-list reconciliation-order">
      <text class="info-section-title">外协订单信息</text>
      <view class="detail-row"><text>订单号</text><text>{{ orderContext.order.orderNo }}</text></view>
      <view v-if="orderContext.order.status" class="detail-row"><text>订单状态</text><text>{{ orderStatusLabels[orderContext.order.status] || '未知状态' }}</text></view>
      <view v-if="orderContext.order.vendorNameSnapshot" class="detail-row"><text>供应商</text><text>{{ orderContext.order.vendorNameSnapshot }}</text></view>
      <view v-if="orderContext.order.productNameSnapshot" class="detail-row"><text>项目产品</text><text>{{ orderContext.order.productNameSnapshot }}</text></view>
      <view v-if="orderContext.order.productQtySnapshot != null" class="detail-row"><text>项目数量</text><text>{{ orderContext.order.productQtySnapshot }} {{ orderContext.order.productUnitSnapshot || '' }}</text></view>
      <view v-if="orderContext.order.plannedStartDate" class="detail-row"><text>计划开始</text><text>{{ formatDate(orderContext.order.plannedStartDate) }}</text></view>
      <view v-if="orderContext.order.plannedEndDate" class="detail-row"><text>计划结束</text><text>{{ formatDate(orderContext.order.plannedEndDate) }}</text></view>
    </view>
    <view v-else-if="orderContextError" class="reconciliation-order">
      <text class="form-error">{{ orderContextError }}</text>
      <button class="secondary-submit" @click="loadReconciliationContext">重新读取订单及收货</button>
    </view>
    <label class="form-field"><text>对账单号 *</text><input v-model="form.reconciliationNo" :disabled="!!editId"/></label>
    <view class="rule-note">基础服务费由已确认的修好返回数量 × 订单服务单价计算，未修好返回不计费。</view>
    <template v-if="legacyReconciliation">
      <label class="form-field"><text>调整金额（元）</text><input v-model="form.adjustmentAmount" placeholder="0.00，可填写负数"/></label>
      <label class="form-field"><text>调整原因（非零调整必填）</text><textarea v-model="form.adjustmentReason" maxlength="500"/></label>
    </template>
    <TaxAmountFields v-else v-model:amount="form.finalPayableAmount" v-model:tax-rate="form.finalTaxRate"
      amount-label="最终含税应付总额（元）*" net-label="最终税后金额（元）"
      :amount-disabled="saving" :locked="saving || finalTaxRateLocked" />
  </template>
  <template v-else><label class="form-field"><text>外协维修订单 *</text><BusinessPicker :disabled="!!editId||saving" :model-value="form.orderId" :options="orderOptions" @update:model-value="loadOrder"/></label><label v-if="type==='issue'" class="form-field"><text>发出单号 *</text><input v-model="form.issueNo" :disabled="!!editId"/></label><label v-if="type==='receipt'" class="form-field"><text>返回单号 *</text><input v-model="form.receiptNo" :disabled="!!editId"/></label></template>
  <template v-if="type==='order'||type==='issue'||type==='receipt'">
    <view v-for="(line,index) in lines" :key="index" class="repair-line">
      <view class="line-head"><text>维修明细 {{ index+1 }}</text><button v-if="type==='order'&&lines.length>1" :disabled="saving" @click="lines.splice(index,1)">移除</button></view>
      <template v-if="type==='order'">
        <label class="form-field"><text>送修数量 *</text><input v-model="line.quantity" type="digit"/></label>
        <TaxAmountFields v-model:amount="line.servicePrice" v-model:tax-rate="line.taxRate"
          amount-label="参考含税服务单价（元）*" net-label="参考税后单价（元）"
          :amount-disabled="saving" :locked="saving || line.taxRateLocked" />
      </template>
      <template v-else><text>送修数量 {{ line.quantity }}</text><label v-if="type==='issue'" class="form-field"><text>发出数量</text><input v-model="line.issueQty" type="digit" placeholder="不填写则不发出此项"/></label><template v-else><label class="form-field"><text>修好返回数量</text><input v-model="line.repairedQty" type="digit" placeholder="0"/></label><label class="form-field"><text>未修好返回数量</text><input v-model="line.unrepairedQty" type="digit" placeholder="0"/></label></template></template>
    </view>
    <button v-if="type==='order'&&product&&lines.length<25" class="add-line" :disabled="saving" @click="lines.push(emptyRepairLine())">＋ 新增维修明细</button>
  </template>
  <label class="form-field"><text>{{ type==='receipt'?'返回备注 *':type==='reconciliation'&&!editId?'对账备注 *':'备注' }}</text><textarea v-model="form.remark" maxlength="500"/></label></view>
  <ReconciliationReceiptTrace v-if="ready && orderContext?.receipts != null" :receipts="orderContext.receipts" />
  <text v-if="error" class="form-error">{{ error }}</text><button v-if="ready" class="primary-submit" :disabled="saving||selecting" @click="save">{{ saving?'提交中…':selecting?'读取中…':editId?'保存修改':'确认创建' }}</button><button v-else-if="error" class="primary-submit" @click="load">重新加载</button></template></view></template>

<style scoped>
.repair-line{margin-top:24rpx;padding:20rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx}.line-head{display:flex;align-items:center;justify-content:space-between;font-size:24rpx;font-weight:700}.line-head button{margin:0;padding:0 16rpx;font-size:22rpx;color:#c34545}.add-line{margin-top:20rpx;font-size:24rpx;color:var(--zx-color-primary)}.rule-note{padding:18rpx;border-radius:16rpx;background:#fff6df;color:#875d19;font-size:21rpx;line-height:1.55}.product-card{display:flex;justify-content:space-between;gap:18rpx;padding:18rpx;border-radius:16rpx;background:var(--zx-color-primary-soft);font-size:22rpx}.product-card text:first-child{font-weight:850}.picker-like{min-height:76rpx;padding:0 18rpx;border:1rpx solid var(--zx-color-border);border-radius:14rpx;background:#fff;line-height:76rpx}.reconciliation-order{padding:20rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx}
.form-error { padding: 0; background: transparent; overflow-wrap: anywhere; }
</style>
