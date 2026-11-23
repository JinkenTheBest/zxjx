<template>
  <el-drawer v-model="visible" append-to-body :title="form.id ? '成本调整草稿' : '新建成本调整'" size="min(1080px, 100vw)" :close-on-click-modal="false" :close-on-press-escape="!busy" :show-close="!busy" :before-close="beforeClose" @closed="closed">
    <div v-loading="loading" class="stock-cost-form">
      <p v-if="error && !priceError" ref="errorAlertRef" class="stock-cost-form__error" role="alert">{{ error }}</p>
      <section><header><span>01</span><div><h3>原入库来源</h3><p>选择已确认采购入库明细，按其对应整批数量调价。</p></div></header>
        <p v-if="batchId">已固定所选采购入库批次，整批调价。</p>
        <StockCostSourceSelect v-if="!batchId && canCreate && (!form.id || sourcePickerOpen)" :warehouse-id="warehouseId" :active="visible" :disabled="busy || loading" @update:model-value="selectSource" />
        <el-descriptions v-if="sourceView" :column="2" border class="mt-12px">
          <el-descriptions-item label="原入库单号">{{ sourceView.sourceDocumentNo }}</el-descriptions-item><el-descriptions-item label="仓库">{{ sourceView.warehouseName }}</el-descriptions-item>
          <el-descriptions-item label="存货编码">{{ sourceView.materialCode || '—' }}</el-descriptions-item><el-descriptions-item label="存货名称">{{ sourceView.materialName }}</el-descriptions-item>
          <el-descriptions-item label="规格型号">{{ sourceView.specModel || '—' }}</el-descriptions-item><el-descriptions-item label="单位">{{ sourceView.unit || '—' }}</el-descriptions-item>
          <el-descriptions-item label="调整数量（整批）">{{ formatCostQuantity(sourceView.inboundQty) }}</el-descriptions-item><el-descriptions-item label="当前库存数量">{{ formatCostQuantity(sourceView.currentRemainingQty) }}</el-descriptions-item>
          <el-descriptions-item label="原入库单价（元）">{{ formatCostPrice(sourceView.originalUnitPrice) }}</el-descriptions-item><el-descriptions-item label="当前有效单价（元）">{{ formatCostPrice(sourceView.currentUnitPrice) }}</el-descriptions-item>
        </el-descriptions>
        <el-button v-if="!batchId && form.id && canCreate && canEdit && !sourcePickerOpen" class="mt-12px" :disabled="busy" @click="sourcePickerOpen = true">重新选择来源</el-button>
      </section>
      <section><header><span>02</span><div><h3>正式价格与原因</h3><p>保存后仍为草稿；提交后依次由仓库核对、财务审核入账。</p></div></header>
        <el-form label-position="top" :disabled="busy || loading || !canEdit" @submit.prevent="save">
          <TaxMoneyFields
            v-model:tax-rate="form.taxRate"
            :amount="form.targetUnitPrice"
            :locked="isTaxRateLocked(savedTaxRate)"
            :disabled="busy || loading || !canEdit"
            net-label="税后单价（元）"
          >
            <el-form-item label="正式含税单价（元）" required :error="priceError"><el-input ref="priceInputRef" v-model="form.targetUnitPrice" inputmode="decimal" maxlength="25" placeholder="大于0，最多8位小数" /></el-form-item>
          </TaxMoneyFields>
          <el-form-item label="调整原因" required><el-input v-model="form.reason" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="填写正式价格依据及调整原因" /></el-form-item>
        </el-form>
      </section>
      <section v-if="startNodes.length"><header><span>03</span><div><h3>选择办理人</h3><p>按当前审批流程要求选择办理人员。</p></div></header>
        <div v-for="node in startNodes" :key="node.id" class="stock-cost-person"><span>{{ node.name }}</span><span>{{ selectedUsers[node.id]?.map(user => user.nickname).join('、') || '尚未选择' }}</span><el-button :disabled="busy || !canSubmit" @click="chooseUsers(node.id)">选择人员</el-button></div>
      </section>
    </div>
    <template #footer><div class="stock-cost-footer"><span>调价不改变库存数量，拒绝后请另建申请。</span><div><el-button v-if="form.id && canEdit" type="danger" plain :disabled="busy || loading" @click="deleteDraft">删除草稿</el-button><el-button :disabled="busy" @click="close">关闭</el-button><el-button :loading="busy" :disabled="loading || !canEdit" @click="save">保存草稿</el-button><el-button v-if="form.id" type="primary" :loading="busy" :disabled="loading || !canSubmit" @click="submitDraft">提交审批</el-button></div></div></template>
    <UserSelectForm v-if="visible && canSubmit" ref="userSelectRef" @confirm="selectUserConfirm" />
  </el-drawer>
</template>
<script setup lang="ts">
import { ProjectStockCostAdjustmentApi, type StockCostAdjustmentDetail, type StockCostAdjustmentSource } from '@/api/project/stockCostAdjustment'
import { checkPermi } from '@/utils/permission'
import { CandidateStrategy } from '@/components/SimpleProcessDesignerV2/src/consts'
import StockCostSourceSelect from './StockCostSourceSelect.vue'
import UserSelectForm from '@/components/UserSelectForm/index.vue'
import TaxMoneyFields from '@/views/project/shared/TaxMoneyFields.vue'
import { isTaxRateLocked, taxRateError, taxRateText } from '@/views/project/shared/taxMoney'
import { formatCostQuantity, formatCostPrice, stockCostError } from './stockCostAdjustmentDisplay'
const props = defineProps<{ warehouseId?: string; batchId?: string }>()
const emit = defineEmits<{ success: [id: string]; deleted: [id: string] }>()
const message = useMessage()
const visible = ref(false), busy = ref(false), loading = ref(false), error = ref('')
const form = reactive({ id: '', requestKey: '', targetUnitPrice: '', taxRate: '0', reason: '' })
const savedTaxRate = ref('0')
const priceError = computed(() => error.value.startsWith('成本调整保存失败：正式单价') ? error.value : '')
const priceInputRef = ref<{ focus: () => void; $el: HTMLElement }>()
const errorAlertRef = ref<HTMLElement>()
watch(error, async (value) => {
  if (!value || !visible.value) return
  await nextTick()
  if (error.value !== value || !visible.value) return
  if (priceError.value) {
    priceInputRef.value?.$el.scrollIntoView({ block: 'center' })
    priceInputRef.value?.focus()
  } else errorAlertRef.value?.scrollIntoView({ block: 'nearest' })
}, { flush: 'sync' })
const selectedSource = ref<StockCostAdjustmentSource>(), detail = ref<StockCostAdjustmentDetail>(), preview = ref<StockCostAdjustmentDetail>()
const sourcePickerOpen = ref(false)
const has = (action: string) => checkPermi([`project:stock-cost-adjustment:${action}`])
const canCreate = computed(() => has('create'))
const canEdit = computed(() => visible.value && (!form.id ? canCreate.value : has('query') && has('update') && detail.value?.status === 'draft' && detail.value.canUpdate))
const canSubmit = computed(() => visible.value && !!form.id && has('submit') && detail.value?.status === 'draft' && detail.value.canSubmit)
const sourceView = computed(() => selectedSource.value || detail.value)
const inScope = (source: StockCostAdjustmentSource | StockCostAdjustmentDetail) =>
  (!props.warehouseId || source.warehouseId === props.warehouseId) && (!props.batchId || source.batchId === props.batchId)
const startNodes = computed(() => (preview.value?.approvalDetail?.activityNodes || []).filter(node => node.candidateStrategy === CandidateStrategy.START_USER_SELECT && !node.candidateUsers?.length && !node.tasks?.length))
type SelectedUser = { id: string; nickname: string; rawId: string | number }
const selectedUsers = ref<Record<string, SelectedUser[]>>({})
const userSelectRef = ref<InstanceType<typeof UserSelectForm>>()
let generation = 0, savedSnapshot = ''
let userSelection: { generation: number; index: number; nodeId: string; preview: StockCostAdjustmentDetail } | undefined
const snapshot = () => JSON.stringify([sourceView.value?.sourceDocumentId, sourceView.value?.sourceItemId, sourceView.value?.warehouseId, form.targetUnitPrice, form.taxRate, form.reason])
const resetPreview = () => { preview.value = undefined; selectedUsers.value = {}; userSelection = undefined }
const loadSavedDraft = (data: StockCostAdjustmentDetail) => {
  detail.value = data
  selectedSource.value = undefined
  savedTaxRate.value = taxRateText(data.taxRate)
  Object.assign(form, { id: data.id, requestKey: data.requestKey, targetUnitPrice: data.targetUnitPrice, taxRate: savedTaxRate.value, reason: data.reason })
  savedSnapshot = snapshot()
}
const selectSource = (source: StockCostAdjustmentSource) => {
  if (!visible.value || busy.value || loading.value || !canCreate.value || (form.id && !canEdit.value)) return
  if (!inScope(source)) { error.value = '改价来源选择失败：来源不属于当前仓库或批次'; return }
  selectedSource.value = source; sourcePickerOpen.value = false; form.targetUnitPrice = ''; error.value = ''; resetPreview()
}
const closed = () => { busy.value = false; generation++; userSelection = undefined; preview.value = undefined; selectedUsers.value = {}; detail.value = undefined; selectedSource.value = undefined; loading.value = false }
const close = () => { if (!busy.value) { visible.value = false; closed() } }
const beforeClose = (done: () => void) => { if (!busy.value) { close(); done() } }
const open = async (id?: string) => {
  if (busy.value) return
  const current = ++generation
  visible.value = true; loading.value = false; error.value = ''; detail.value = undefined; selectedSource.value = undefined; sourcePickerOpen.value = false; resetPreview(); savedSnapshot = ''
  Object.assign(form, { id: id || '', requestKey: id ? '' : crypto.randomUUID(), targetUnitPrice: '', taxRate: '0', reason: '' })
  savedTaxRate.value = '0'
  if (!id) {
    if (!canCreate.value) { error.value = '成本调整新建失败：没有新建权限'; return }
    if (!props.batchId) return
    loading.value = true
    try {
      const page = await ProjectStockCostAdjustmentApi.getSourcePage({ pageNo: 1, pageSize: 1, warehouseId: props.warehouseId, batchId: props.batchId })
      if (current !== generation || !visible.value || !canCreate.value) return
      if (page.total !== 1 || page.list.length !== 1 || !inScope(page.list[0])) throw new Error('库存成本调整失败：所选批次不是可调价的采购入库来源，或没有来源查看权限')
      selectedSource.value = page.list[0]
    } catch (cause) { if (current === generation) error.value = stockCostError('所选批次加载失败', cause) }
    finally { if (current === generation) loading.value = false }
    return
  }
  if (!has('query')) { error.value = '成本调整草稿加载失败：没有查询权限'; return }
  loading.value = true
  try {
    const data = await ProjectStockCostAdjustmentApi.getDetail(id)
    if (current !== generation || !visible.value || !has('query')) return
    if (!inScope(data)) { error.value = '成本调整草稿加载失败：记录不属于当前仓库或批次'; return }
    if (data.status !== 'draft' || !((has('update') && data.canUpdate) || (has('submit') && data.canSubmit))) { error.value = '成本调整草稿加载失败：仅可编辑或提交有办理资格的草稿，拒绝后请另建申请'; return }
    loadSavedDraft(data)
  } catch (cause) { if (current === generation) error.value = stockCostError('成本调整草稿加载失败', cause) }
  finally { if (current === generation) loading.value = false }
}
const save = async () => {
  if (busy.value || loading.value) return
  error.value = ''
  if (!canEdit.value) { error.value = '成本调整保存失败：没有草稿编辑权限或当前状态不可编辑'; return }
  const current = generation, updating = !!form.id, action = updating ? 'update' : 'create'
  try {
    const source = sourceView.value
    if (!source) { error.value = '成本调整保存失败：请选择原采购入库来源'; return }
    if (!inScope(source)) { error.value = '成本调整保存失败：来源不属于当前仓库或批次'; return }
    if (!/^(?:0|[1-9]\d{0,15})(?:\.\d{1,8})?$/.test(form.targetUnitPrice) || !/[1-9]/.test(form.targetUnitPrice)) { error.value = '成本调整保存失败：正式单价必须大于0，最多16位整数和8位小数'; return }
    const invalidTaxRate = taxRateError(form.taxRate)
    if (invalidTaxRate) { error.value = `成本调整保存失败：${invalidTaxRate}`; return }
    if (!form.reason.trim() || form.reason.length > 500) { error.value = '成本调整保存失败：调整原因必填，最多500字'; return }
    if (!form.requestKey) { error.value = '成本调整保存失败：草稿请求信息缺失，请重新打开'; return }
    busy.value = true
    const data = { ...(updating ? { id: form.id } : {}), requestKey: form.requestKey, sourceDocumentId: source.sourceDocumentId, sourceItemId: source.sourceItemId, warehouseId: source.warehouseId, targetUnitPrice: form.targetUnitPrice, taxRate: taxRateText(form.taxRate), reason: form.reason.trim() }
    const result = updating ? await ProjectStockCostAdjustmentApi.update(data) : await ProjectStockCostAdjustmentApi.create(data)
    if (current !== generation || !visible.value || !has(action)) return
    if (updating ? result !== true : typeof result !== 'string' || !/^[1-9]\d*$/.test(result)) throw new Error('未确认保存结果，请重试')
    if (!updating) form.id = result as string
    savedTaxRate.value = data.taxRate
    form.taxRate = savedTaxRate.value
    form.reason = data.reason; savedSnapshot = snapshot(); resetPreview()
    message.success('成本调整草稿已保存'); emit('success', form.id)
    if (has('query')) {
      try {
        const fresh = await ProjectStockCostAdjustmentApi.getDetail(form.id)
        if (current === generation && visible.value && has('query')) {
          if (!inScope(fresh)) throw new Error('库存成本调整失败：返回记录不属于当前仓库或批次')
          loadSavedDraft(fresh)
        }
      } catch (cause) { if (current === generation) error.value = `草稿已保存；${stockCostError('办理资格刷新失败', cause)}` }
    }
  } catch (cause) { if (current === generation) error.value = stockCostError('成本调整保存失败', cause) }
  finally { if (current === generation) busy.value = false }
}
const deleteDraft = async () => {
  if (busy.value || loading.value || !form.id || !canEdit.value) return
  const current = generation, id = form.id
  busy.value = true; error.value = ''
  try {
    try { await message.confirm('确认删除这张成本调整草稿？删除后将从列表移除。', '删除草稿') }
    catch (cause) { if (cause === 'cancel' || cause === 'close') return; throw cause }
    if (current !== generation || !visible.value || !canEdit.value || form.id !== id) return
    await ProjectStockCostAdjustmentApi.deleteDraft(id)
    if (current !== generation || !visible.value) return
    message.success('成本调整草稿已删除'); emit('deleted', id); visible.value = false; closed()
  } catch (cause) { if (current === generation) error.value = stockCostError('成本调整草稿删除失败', cause) }
  finally { if (current === generation) busy.value = false }
}
const chooseUsers = async (id: string) => {
  const index = startNodes.value.findIndex(node => node.id === id)
  if (busy.value || !canSubmit.value || index < 0 || !preview.value) return
  const selection = { generation, index, nodeId: id, preview: preview.value }
  userSelection = selection
  try {
    if (!userSelectRef.value) throw new Error('库存成本调整失败：办理人选择无效')
    await userSelectRef.value.open(index, selectedUsers.value[id]?.map(user => ({ id: user.rawId, nickname: user.nickname })))
  } catch (cause) { if (userSelection === selection && selection.generation === generation && visible.value) error.value = stockCostError('办理人选择失败', cause) }
}
const selectUserConfirm = (index: number, users: { id: string | number; nickname: string }[]) => {
  const selection = userSelection
  if (busy.value || !canSubmit.value || !selection || selection.generation !== generation || selection.index !== index || selection.preview !== preview.value || startNodes.value[index]?.id !== selection.nodeId) return
  userSelection = undefined
  try {
    selectedUsers.value[selection.nodeId] = users.map(user => {
      const value = typeof user.id === 'string' ? user.id : Number.isSafeInteger(user.id) ? String(user.id) : ''
      if (!/^[1-9]\d{0,18}$/.test(value) || BigInt(value) > 9223372036854775807n || !user.nickname?.trim()) throw new Error('库存成本调整失败：办理人选择无效')
      return { id: value, nickname: user.nickname, rawId: user.id }
    })
    error.value = ''
  } catch (cause) { error.value = stockCostError('办理人选择失败', cause) }
}
const submitDraft = async () => {
  if (busy.value || loading.value) return
  error.value = ''
  if (!canSubmit.value) { error.value = '成本调整提交失败：没有提交权限或当前状态不可提交'; return }
  if (snapshot() !== savedSnapshot) { error.value = '成本调整提交失败：请先保存草稿修改'; return }
  const current = generation
  busy.value = true
  try {
    const data = await ProjectStockCostAdjustmentApi.getSubmitPreview(form.id)
    if (current !== generation || !visible.value || !has('submit')) return
    if (!data.canSubmit || data.status !== 'draft' || !data.approvalDetail) { error.value = '成本调整提交失败：当前草稿不可提交或审批流程尚未配置'; return }
    preview.value = data; userSelection = undefined
    const people: Record<string, string[]> = {}
    for (const node of startNodes.value) {
      if (!selectedUsers.value[node.id]?.length)  { error.value = `成本调整提交失败：请选择${node.name}的办理人`; return }
      people[node.id] = selectedUsers.value[node.id].map(user => user.id)
    }
    try { await message.confirm('提交后进入仓库核对，确认提交成本调整审批？') }
    catch (cause) { if (cause === 'cancel' || cause === 'close') return; throw cause }
    if (current !== generation || !visible.value || !has('submit')) return
    const result = await ProjectStockCostAdjustmentApi.submit({ adjustmentId: form.id, ...(Object.keys(people).length ? { startUserSelectAssignees: people } : {}) })
    if (current !== generation || !visible.value || !has('submit')) return
    if (typeof result !== 'string' || !result.trim()) throw new Error('未确认提交流程结果，请重试')
    message.success('成本调整已提交审批'); emit('success', form.id); visible.value = false; closed()
  } catch (cause) { if (current === generation) error.value = stockCostError('成本调整提交失败', cause, { missingNodesAsRoles: true }) }
  finally { if (current === generation) busy.value = false }
}
watch(() => [has('query'), has('create'), has('update'), has('submit')], () => {
  generation++; userSelection = undefined; busy.value = false; loading.value = false; resetPreview()
  if (!has('query')) detail.value = undefined
  if (!has('create')) selectedSource.value = undefined
  if (visible.value) error.value = '成本调整办理权限已变化，请重新打开核对；进行中的操作结果请刷新确认'
}, { flush: 'sync' })
onBeforeUnmount(() => { generation++; userSelection = undefined })
watch(() => [props.warehouseId, props.batchId], () => { visible.value = false; closed() }, { flush: 'sync' })
defineExpose({ open })
</script>
<style scoped>
.stock-cost-form { display: grid; grid-template-columns: minmax(0, 1fr); gap: 16px; }
.stock-cost-form section { padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.stock-cost-form header { display: flex; gap: 12px; margin-bottom: 14px; }
.stock-cost-form header > span { width: 30px; height: 30px; display: grid; place-items: center; border-radius: 50%; color: var(--ui-gold-700); background: var(--ui-gold-050); }
.stock-cost-form h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }
.stock-cost-form p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.stock-cost-form p.stock-cost-form__error { color: var(--el-color-danger); overflow-wrap: anywhere; }
.stock-cost-person, .stock-cost-footer { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.stock-cost-person { padding: 8px 0; }.stock-cost-footer > span { color: var(--ui-text-secondary); font-size: 12px; }
.stock-cost-footer > div { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 8px; }
.stock-cost-footer > div :deep(.el-button) { margin-left: 0; }
.stock-cost-form :deep(.el-descriptions__content) { overflow-wrap: anywhere; }
@media (max-width: 760px) { .stock-cost-footer { align-items: flex-end; flex-direction: column; } }
</style>



