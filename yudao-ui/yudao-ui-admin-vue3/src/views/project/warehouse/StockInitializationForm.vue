<template>
  <Dialog v-model="visible" title="首次库存初始化" width="min(560px, calc(100vw - 32px))" :close-on-click-modal="!saving" :close-on-press-escape="!saving" :show-close="!saving" @close="close">
    <div class="initialization-intro"><span>INITIAL STOCK</span><h3>确认本仓初始库存</h3><p>填写名称和初始库存，规格与单位可不填；单价按本仓库设置填写。确认后通过出入库变更库存。</p></div>
    <p v-if="error" class="initialization-error" role="alert">{{ error }}</p>
    <el-form v-if="visible" class="initialization-form" :model="form" label-width="90px" :disabled="saving || loading" v-loading="loading" @submit.prevent="submitForm">
      <el-form-item label="名称" required><el-input v-model="form.materialName" maxlength="200" placeholder="请输入名称" /></el-form-item>
      <el-form-item label="规格"><el-input v-model="form.specModel" maxlength="200" placeholder="选填规格型号" /></el-form-item>
      <el-form-item label="单位"><el-input v-model="form.unit" maxlength="32" placeholder="选填单位" /></el-form-item>
      <el-form-item label="初始库存" required><el-input v-model="form.quantity" inputmode="decimal" maxlength="32" placeholder="大于等于0，最多4位小数" /></el-form-item>
      <TaxMoneyFields v-model:tax-rate="form.taxRate" :amount="form.unitPrice" :disabled="saving || loading || !form.unitPrice" net-label="税后初始单价">
        <el-form-item label="含税初始单价" label-position="top" :required="initialPriceRequired">
          <el-input v-model="form.unitPrice" inputmode="decimal" maxlength="32" :placeholder="initialPriceRequired ? '必填，最多8位小数' : '选填，最多8位小数'" @update:model-value="clearUnpricedTax" />
        </el-form-item>
      </TaxMoneyFields>
      <p v-if="!initialPriceRequired" class="initialization-note">本仓库允许不填写单价；未填价的成品可正常出库，用于材料领料时须有价格。</p>
    </el-form>
    <template #footer><el-button :disabled="saving" @click="close">取消</el-button><el-button v-if="checkPermi(['project:stock-initialization:create'])" type="primary" :loading="saving" :disabled="loading || !configReady" @click="submitForm">确认初始化</el-button></template>
  </Dialog>
</template>

<script setup lang="ts">
import { StockInitializationApi, normalizeInitializationInput } from '@/api/project/warehouse/initialization'
import { ProjectWarehouseApi, normalizeWarehouseId } from '@/api/project/warehouse'
import { checkPermi } from '@/utils/permission'
import { StockInitializationValidationError, formatInitializationAmount } from '@/utils/stockInitializationDecimal'
import TaxMoneyFields from '@/views/project/shared/TaxMoneyFields.vue'
import { calculateNetAmount, formatTaxMoney } from '@/views/project/shared/taxMoney'
import { warehouseError } from './warehouseError'

const props = defineProps<{ warehouseId: string }>()
const emit = defineEmits<{ success: [warehouseId: string] }>()
const message = useMessage()
const visible = ref(false)
const saving = ref(false)
const error = ref('')
const createEmptyForm = () => ({ materialName: '', specModel: '', unit: '', quantity: '0', unitPrice: '', taxRate: '0' })
const form = reactive(createEmptyForm())
const clearUnpricedTax = (price: string) => {
  if (!price.trim()) form.taxRate = '0'
}
const loading = ref(false)
const configReady = ref(false)
const initialPriceRequired = ref(true)
let generation = 0
const close = () => {
  generation++
  visible.value = false
  saving.value = false
  error.value = ''
  loading.value = false
  configReady.value = false
  initialPriceRequired.value = true
  Object.assign(form, createEmptyForm())
}
const permissionError = () => !checkPermi(['project:stock-initialization:create']) ? '首次库存初始化失败：没有初始化操作权限' : ''
const open = async () => {
  close()
  visible.value = true
  error.value = permissionError()
  const warehouseId = normalizeWarehouseId(props.warehouseId)
  if (!warehouseId) error.value = '首次库存初始化失败：请从具体仓库进入'
  if (error.value || !warehouseId) return
  const current = generation
  loading.value = true
  try {
    const warehouse = await ProjectWarehouseApi.getWarehouse(warehouseId)
    if (normalizeWarehouseId(warehouse.id) !== warehouseId) throw new Error('仓库配置响应不一致')
    if (current === generation && visible.value) {
      initialPriceRequired.value = warehouse.initialPriceRequired !== false
      configReady.value = true
    }
  } catch (cause) {
    if (current === generation && visible.value) error.value = warehouseError('库存初始化配置读取失败', cause)
  } finally {
    if (current === generation) loading.value = false
  }
}
const reportError = (cause: unknown) => {
  const text = typeof cause === 'string' ? cause : cause instanceof Error ? cause.message : ''
  const businessReason = /^库存初始化失败：(初始数量不能为空且不能小于零|初始数量必须大于零|初始单价必须大于零|初始数量最多14位整数和4位小数|初始单价最多16位整数和8位小数|请选择具体仓库|请选择具体物料|当前登录信息缺失|所选仓库物料已有库存业务记录，不能重复初始化|重复确认的数量或单价与首次确认不一致|初始化来源记录不完整或关联不一致，请核对|库存余额异常，请核对后再初始化|库存记录精度与确认金额不一致，请完成初始化精度迁移后重试|库存或确认记录写入失败，已取消操作|所选仓库已停用|本仓库初始单价必填且必须大于零|名称必填且最多200个字符，规格最多200个字符，单位最多32个字符|名称建档与旧物料编号不能同时提交|自动档案编码与名称规格单位不一致，请联系管理员核对|存在多个同名称、规格和单位的档案，请先核对档案|名称规格单位已变化，请刷新后重试)(?: 当前数据没有变化，请根据提示调整后重试。)?$/.exec(text)?.[1]
  if (!(cause instanceof StockInitializationValidationError) && !businessReason) return warehouseError('首次库存初始化失败', cause)
  const result = businessReason ? `首次库存初始化失败：${businessReason}` : text
  console.error(result, cause)
  return result
}
const submitForm = async () => {
  if (!visible.value || saving.value || loading.value || !configReady.value) return
  error.value = permissionError()
  if (error.value) return
  const current = generation
  const warehouseId = props.warehouseId
  const isCurrent = () => current === generation && visible.value && warehouseId === props.warehouseId
  try {
    const payload = normalizeInitializationInput({ warehouseId, ...form })
    if (initialPriceRequired.value && payload.unitPrice === undefined) throw new StockInitializationValidationError('本仓库初始单价必填')
    saving.value = true
    try {
      const netUnitPrice = calculateNetAmount(payload.unitPrice, payload.taxRate)
      const taxRate = payload.unitPrice == null ? '—' : `${formatTaxMoney(payload.taxRate ?? '0')}%`
      await message.confirm(`确认在本仓为“${payload.materialName}”首次建立库存？初始数量：${payload.quantity}，含税初始单价：${formatTaxMoney(payload.unitPrice)}，税率：${taxRate}，去税初始单价：${formatTaxMoney(netUnitPrice)}。确认后不能直接修改库存。`, '首次库存初始化确认')
    } catch (cause) {
      if (cause === 'cancel' || cause === 'close') return
      throw cause
    }
    if (!isCurrent()) return
    error.value = permissionError()
    if (error.value) return
    const result = await StockInitializationApi.confirm(payload)
    if (!isCurrent()) return
    message.success(result.amount === null ? '首次库存初始化成功，单价未填写' : `首次库存初始化成功，含税初始金额 ${formatInitializationAmount(result.amount)}，去税初始金额 ${formatTaxMoney(result.netAmount, 2, true)}`)
    close()
    emit('success', warehouseId)
  } catch (cause) {
    if (isCurrent()) error.value = reportError(cause)
  } finally {
    if (current === generation) saving.value = false
  }
}
watch(() => props.warehouseId, close, { flush: 'sync' })
onBeforeUnmount(close)
defineExpose({ open })
</script>

<style scoped lang="scss">
.initialization-intro { margin-bottom: 16px; padding: 4px 2px 14px; border-bottom: 1px solid var(--ui-border); }
.initialization-intro span { color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }
.initialization-intro h3 { margin: 6px 0; color: var(--ui-navy-900); font-size: 17px; }
.initialization-intro p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; line-height: 1.7; }
.initialization-form { padding: 20px 16px 4px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.initialization-note { color: var(--ui-text-secondary); font-size: 12px; line-height: 1.6; }
.initialization-error { color: var(--el-color-danger); overflow-wrap: anywhere; }
</style>
