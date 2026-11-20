<template>
  <Dialog v-model="visible" :title="form.id ? '编辑采购入库草稿' : '新增采购入库'" class="inbound-form-dialog" width="min(1180px, calc(100vw - 32px))" :close-on-click-modal="!busy" :close-on-press-escape="!busy" :before-close="beforeClose" @closed="handleClosed">
    <div v-loading="busy" class="inbound-form-shell">
      <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mb-16px" />
      <el-button v-if="loadFailed" class="mb-16px" @click="open({ id: editId, warehouseId: currentWarehouseId })">重新加载</el-button>
      <el-form class="inbound-form" label-position="top" :disabled="busy || loadFailed">
        <section class="inbound-form__section"><header><span>01</span><div><h3>入库主体</h3><p>选择采购审批及采购归属，填写本次入库日期。</p></div></header><div class="purchase-form-grid">
          <el-form-item label="入库单号" required><el-input v-model="form.inboundNo" maxlength="64" placeholder="请输入入库单号" /></el-form-item>
          <el-form-item label="采购来源类型" required><el-select v-model="sourceOwnerType" @update:model-value="changeSourceType"><el-option label="项目采购" value="PROJECT" /><el-option label="公司采购" value="COMPANY" /></el-select></el-form-item>
          <el-form-item label="采购审批" required><PurchasePlanSelect v-model="form.planApprovalId" :owner-type="sourceOwnerType" :selected-source="selectedSource" :active="visible" @update:model-value="changePlan" /></el-form-item>
          <el-form-item label="采购归属" required>
            <el-select v-model="selectedOwner" :disabled="!form.planApprovalId || projectsLoading" :loading="projectsLoading" placeholder="请选择采购审批中的项目或公司" @update:model-value="changeOwner()">
              <el-option v-for="project in projects" :key="ownerKey(project)" :value="ownerKey(project)" :label="isProjectReceived(project) ? `${project.projectName}（已入库）` : project.projectName" :disabled="isProjectReceived(project)" />
            </el-select>
            <el-button v-if="projectError" link type="danger" :disabled="capacityLoading" @click="loadProjects()">{{ projectError }}，点击重试</el-button>
            <el-button v-else-if="projectCapacityUnknown" link type="warning" :disabled="capacityLoading" @click="loadProjects()">部分项目入库状态未核实，点击重试</el-button>
          </el-form-item>
          <el-form-item label="入库日期" required><el-date-picker v-model="form.inboundDate" type="date" value-format="YYYY-MM-DD" class="!w-100%" /></el-form-item>
        </div>
        </section>
        <section class="inbound-form__section"><header><span>02</span><div><h3>采购入库明细</h3><p>勾选进入当前仓库的未入库明细，每条按审批数量一次完整入库。物料与单价沿用采购审批。</p></div></header>
        <el-alert v-if="capacityError" :title="capacityError" type="error" :closable="false" class="mb-12px" /><el-button v-if="capacityError" :disabled="projectsLoading" @click="loadCapacity()">重新加载采购明细</el-button>
        <el-alert v-if="warehouseError" :title="warehouseError" type="error" :closable="false" class="mb-12px"><el-button link type="primary" @click="loadWarehouses">重新加载仓库</el-button></el-alert>
        <el-table v-loading="capacityLoading" :data="rows" border empty-text="选择采购审批后显示物料明细">
          <el-table-column label="入库选择" width="90"><template #default="{ row }"><el-checkbox v-model="row.selected" :disabled="!row.selected && !canSelectSource(row)" :aria-label="`${row.materialName}入库本仓`" /></template></el-table-column>
          <el-table-column label="采购归属" min-width="160" show-overflow-tooltip><template #default="{ row }">{{ row.ownerType === 'COMPANY' ? '公司采购' : row.projectName }}</template></el-table-column>
          <el-table-column label="物料" prop="materialName" min-width="180" show-overflow-tooltip />
          <el-table-column label="入库仓库" min-width="150" show-overflow-tooltip><template #default>{{ currentWarehouseName || '正在核对当前仓库' }}</template></el-table-column>
          <el-table-column label="可入库状态" min-width="180" show-overflow-tooltip><template #default="{ row }">{{ sourceUnavailableReason(row) || '未入库，可整行入库' }}</template></el-table-column>
          <el-table-column label="规格型号" prop="specModel" min-width="120" show-overflow-tooltip />
          <el-table-column label="单位" prop="unit" width="70" />
          <el-table-column label="审批数量" min-width="100"><template #default="{ row }">{{ formatDecimalDisplay(row.qty) }}</template></el-table-column>
          <el-table-column label="单价（元）" min-width="160" show-overflow-tooltip><template #default="{ row }">{{ formatPurchasePrice(row.unitPrice) }}</template></el-table-column>
          <el-table-column label="本次入库数量" min-width="160"><template #default="{ row }">{{ formatDecimalDisplay(row.receiveQty) }}</template></el-table-column>
        </el-table>
        </section>
        <section class="inbound-form__section"><header><span>03</span><div><h3>补充信息</h3><p>按需填写本次到货说明。</p></div></header>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" maxlength="500" :rows="3" /></el-form-item>
        </section>
      </el-form>
    </div>
    <template #footer><div class="inbound-form-footer"><span>保存草稿不会改变库存；可从列表确认入库。</span><div><el-button :disabled="busy" @click="visible = false">取消</el-button><el-button type="primary" :loading="busy" :disabled="loadFailed || capacityLoading || !!capacityError || projectsLoading || !!projectError || warehousesLoading || !!warehouseError" @click="save">保存草稿</el-button></div></div></template>
  </Dialog>
</template>
<script setup lang="ts">
import { PurchaseInboundApi, type PurchaseInbound, type PurchaseCapacity, type PurchaseSourceOwner } from '@/api/project/purchaseInbound'
import { ProjectWarehouseApi, type ProjectWarehouseVO } from '@/api/project/warehouse'
import PurchasePlanSelect from './PurchasePlanSelect.vue'
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { formatPurchasePrice } from './purchaseInboundDisplay'
import { formatDisplayDate } from '@/utils/dateDisplay'
import { toScaledQuantity } from '@/views/project/productOutbound/quantity.mjs'
const emit = defineEmits<{ success: [] }>()
const message = useMessage()
const visible = ref(false)
const busy = ref(false)
const error = ref('')
const loadFailed = ref(false)
const editId = ref<string>()
const capacityLoading = ref(false)
const capacityError = ref('')
const sourceOwnerType = ref<'PROJECT' | 'COMPANY'>('PROJECT')
const selectedSource = ref<{ id: string; planNo: string }>()
const form = reactive<PurchaseInbound>({ warehouseId: '', inboundNo: '', ownerType: 'PROJECT', projectId: '', planApprovalId: '', inboundDate: '', remark: '', items: [] })
const projects = ref<PurchaseSourceOwner[]>([])
const selectedOwner = ref('')
const isCompany = computed(() => selectedOwner.value === 'COMPANY')
const ownerKey = (owner: PurchaseSourceOwner) => owner.ownerType === 'COMPANY' ? 'COMPANY' : `PROJECT:${owner.id}`
const showReceiptStatus = computed(() => !editId.value && sourceOwnerType.value === 'PROJECT')
const isProjectReceived = (owner: PurchaseSourceOwner) => showReceiptStatus.value && owner.fullyReceived === true
const projectsLoading = ref(false)
const projectError = ref('')
const projectCapacityUnknown = computed(() => showReceiptStatus.value && projects.value.some(owner => typeof owner.fullyReceived !== 'boolean'))
let projectSequence = 0
const rows = ref<(PurchaseCapacity & { receiveQty: string; warehouseId: string; warehouseName?: string; selected: boolean })[]>([])
let sequence = 0
let openSequence = 0
let warehouseSequence = 0
const warehouses = ref<ProjectWarehouseVO[]>([])
const warehousesLoading = ref(false)
const warehouseError = ref('')
const currentWarehouseId = ref('')
const currentWarehouseName = computed(() => warehouses.value.find(item => item.id === currentWarehouseId.value)?.name)
const isWarehouseId = (value: unknown): value is string => typeof value === 'string' && /^[1-9]\d{0,18}$/.test(value) && (value.length < 19 || value <= '9223372036854775807')
const isPositiveIntegerQuantity = (value: unknown): value is string => typeof value === 'string' && /^[1-9]\d{0,13}(?:\.0{1,4})?$/.test(value)
const sourceUnavailableReason = (item: PurchaseCapacity) => {
  if (!isPositiveIntegerQuantity(item.qty)) return '采购审批数量必须为正整数，最多14位整数'
  if (item.remainingQty == null) return '采购入库剩余数量未返回，请重新加载明细'
  if (item.receivedQty == null) return '采购已入库数量未返回，请重新加载明细'
  try {
    if (toScaledQuantity(item.qty) <= 0n) return '审批数量无效，请重新加载明细'
    if (toScaledQuantity(item.receivedQty) !== 0n || toScaledQuantity(item.remainingQty) !== toScaledQuantity(item.qty)) return '该明细已入库或剩余数量变化，不能一次全量入库'
  } catch { return '采购数量信息异常，请重新加载明细' }
  return ''
}
const canSelectSource = (item: PurchaseCapacity) => !sourceUnavailableReason(item)
const sourceReceiptStatus = (item: PurchaseCapacity) => {
  if (!isPositiveIntegerQuantity(item.qty) || item.receivedQty == null || item.remainingQty == null) return undefined
  try {
    const qty = toScaledQuantity(item.qty)
    const received = toScaledQuantity(item.receivedQty)
    const remaining = toScaledQuantity(item.remainingQty)
    if (received < 0n || remaining < 0n || received + remaining !== qty) return undefined
    return remaining === 0n
  } catch { return undefined }
}
const loadWarehouses = async () => {
  const current = ++warehouseSequence
  warehousesLoading.value = true; warehouseError.value = ''
  try {
    const data = await ProjectWarehouseApi.getWarehouseSimpleList()
    if (current !== warehouseSequence) return
    if (!Array.isArray(data) || data.some(item => !item.name?.trim() || (typeof item.id === 'number' && !Number.isSafeInteger(item.id)) || !/^[1-9]\d*$/.test(String(item.id)))) throw new Error('仓库选项无效')
    warehouses.value = data.map(item => ({ ...item, id: String(item.id) }))
    if (!warehouses.value.some(item => item.id === currentWarehouseId.value && item.status === 0)) warehouseError.value = '当前仓库不可用，请返回仓库详情核对后重试。'
  } catch { if (current === warehouseSequence) warehouseError.value = '入库仓库加载失败，已保留填写内容，请重试。' }
  finally { if (current === warehouseSequence) warehousesLoading.value = false }
}
const handleClosed = () => { openSequence++; sequence++; projectSequence++; warehouseSequence++ }
const beforeClose = (done: () => void) => { if (!busy.value) done() }
const loadProjects = async () => {
  if (capacityLoading.value) return
  const current = ++projectSequence
  projects.value = []
  projectError.value = ''
  const planId = form.planApprovalId
  const ownerType = sourceOwnerType.value
  if (!planId) { projectsLoading.value = false; return }
  projectsLoading.value = true
  try {
    const data = await PurchaseInboundApi.planProjects(planId, ownerType, showReceiptStatus.value)
    if (current !== projectSequence) return
    if (!Array.isArray(data) || data.some(owner => owner.ownerType !== ownerType)) throw new Error('采购归属与来源类型不一致')
    projects.value = data
  } catch { if (current === projectSequence) projectError.value = '采购归属加载失败' }
  finally { if (current === projectSequence) projectsLoading.value = false }
}
const changeSourceType = () => {
  projectSequence++; sequence++; projects.value = []; projectsLoading.value = false; projectError.value = ''
  selectedSource.value = undefined; form.ownerType = sourceOwnerType.value; form.planApprovalId = ''; selectedOwner.value = ''; form.projectId = ''; form.items = []; rows.value = []; capacityLoading.value = false; capacityError.value = ''; error.value = ''
}
const changePlan = async () => {
  selectedSource.value = undefined; selectedOwner.value = ''; form.projectId = ''; form.items = []; rows.value = []; sequence++; capacityLoading.value = false; capacityError.value = ''
  const current = openSequence, planId = form.planApprovalId, ownerType = sourceOwnerType.value
  await loadProjects()
  if (current !== openSequence || planId !== form.planApprovalId || ownerType !== sourceOwnerType.value || projectError.value) return
  if (ownerType === 'COMPANY' && projects.value.some(owner => owner.ownerType === 'COMPANY')) { selectedOwner.value = 'COMPANY'; await changeOwner() }
}
const changeOwner = async () => {
  const selected = projects.value.find(owner => ownerKey(owner) === selectedOwner.value)
  if (selected && isProjectReceived(selected)) selectedOwner.value = ''
  form.ownerType = sourceOwnerType.value
  form.projectId = selectedOwner.value && selected?.ownerType === 'PROJECT' ? String(selected.id) : ''
  form.items = []; rows.value = []
  await loadCapacity()
}
const loadCapacity = async () => {
  if (projectsLoading.value) return
  const current = ++sequence
  const savedRows = new Map(form.items.map(item => [String(item.planItemId), { receiveQty: String(item.qty), warehouseId: item.warehouseId == null ? '' : String(item.warehouseId), warehouseName: item.warehouseName, selected: true }]))
  rows.value.forEach(item => savedRows.set(item.id, { receiveQty: item.receiveQty, warehouseId: item.warehouseId, warehouseName: item.warehouseName, selected: item.selected }))
  capacityError.value = ''
  if (!form.planApprovalId || !selectedOwner.value) { capacityLoading.value = false; return }
  capacityLoading.value = true
  try {
    const data = await PurchaseInboundApi.planItems(form.planApprovalId, isCompany.value ? undefined : (form.projectId ?? undefined), isCompany.value ? 'COMPANY' : 'PROJECT')
    if (current !== sequence) return
    if (showReceiptStatus.value) {
      const owner = projects.value.find(project => ownerKey(project) === selectedOwner.value)
      if (owner) {
        const states = data.map(sourceReceiptStatus)
        owner.fullyReceived = !states.length || states.includes(undefined) ? null : states.every(state => state === true)
      }
    }
    if ([...savedRows].some(([id, item]) => item.selected && !data.some(source => String(source.id) === id))) {
      capacityError.value = '已选来源明细发生变化，请重新选择采购归属后核对。'
      return
    }
    rows.value = data.map(item => ({ ...item, id: String(item.id), receiveQty: String(item.qty), warehouseId: currentWarehouseId.value, selected: false, ...savedRows.get(String(item.id)) }))
  } catch { if (current === sequence) capacityError.value = '采购明细加载失败，请重试' }
  finally { if (current === sequence) capacityLoading.value = false }
}
const open = async ({ id, warehouseId }: { id?: string; warehouseId: string }) => {
  if (!isWarehouseId(warehouseId)) { message.warning('请从仓库详情进入，确认当前入库仓库后办理。'); return }
  currentWarehouseId.value = warehouseId
  const current = ++openSequence
  busy.value = false
  sequence++
  capacityLoading.value = false
  projectSequence++; projects.value = []; projectsLoading.value = false; projectError.value = ''
  selectedOwner.value = ''; sourceOwnerType.value = 'PROJECT'; selectedSource.value = undefined
  editId.value = id
  error.value = ''
  loadFailed.value = false
  capacityError.value = ''
  rows.value = []
  Object.assign(form, { id: undefined, warehouseId, inboundNo: '', ownerType: 'PROJECT', projectId: '', planApprovalId: '', inboundDate: formatDisplayDate(new Date(), ''), remark: '', items: [] })
  visible.value = true
  const warehouseRequest = loadWarehouses()
  if (!id) { await warehouseRequest; return }
  busy.value = true
  try {
    const data = await PurchaseInboundApi.get(id)
    if (current !== openSequence) return
    if (data.status !== 'draft') throw new Error('只有草稿可以编辑')
    if (!['PROJECT', 'COMPANY'].includes(data.ownerType) || (data.ownerType === 'PROJECT' ? !isWarehouseId(data.projectId) : data.projectId != null)) throw new Error('采购归属信息异常')
    if (data.ownerType === 'COMPANY' && (!isWarehouseId(data.planApprovalId) || !data.planNo?.trim())) throw new Error('公司采购来源名称未返回')
    if (!data.items?.length || data.items.some(item => String(item.warehouseId) !== warehouseId)) {
      loadFailed.value = true; error.value = '采购入库草稿明细与当前仓库不一致，不能在此编辑。'; return
    }
    Object.assign(form, data, { warehouseId, id: String(data.id), projectId: data.projectId == null ? '' : String(data.projectId), planApprovalId: String(data.planApprovalId), inboundDate: formatDisplayDate(data.inboundDate, '') })
    sourceOwnerType.value = data.ownerType
    selectedSource.value = data.planNo?.trim() ? { id: String(data.planApprovalId), planNo: data.planNo } : undefined
    selectedOwner.value = isCompany.value || data.ownerType === 'COMPANY' ? 'COMPANY' : `PROJECT:${form.projectId}`
    await loadProjects()
    if (current !== openSequence) return
    await loadCapacity()
  } catch { if (current === openSequence) { loadFailed.value = true; error.value = '采购入库草稿加载失败，请重新加载' } }
  finally { await warehouseRequest; if (current === openSequence) busy.value = false }
}
const save = async () => {
  if (busy.value || loadFailed.value || capacityLoading.value || capacityError.value || projectsLoading.value || projectError.value || warehousesLoading.value || warehouseError.value) return
  error.value = ''
  if (!form.inboundNo.trim() || !isWarehouseId(form.planApprovalId) || !selectedOwner.value || (!isCompany.value && !isWarehouseId(form.projectId)) || !form.inboundDate) { error.value = '请填写入库单号、采购审批、采购归属和入库日期'; return }
  const current = openSequence
  let saving = false
  try {
    const owner = projects.value.find(owner => ownerKey(owner) === selectedOwner.value && owner.ownerType === sourceOwnerType.value)
    if (!owner) throw new Error('采购入库保存失败：请选择有效的采购归属')
    if (isProjectReceived(owner)) throw new Error('采购入库保存失败：该采购归属已入库')
    if (!isWarehouseId(currentWarehouseId.value) || form.warehouseId !== currentWarehouseId.value) throw new Error('请从仓库详情进入，确认当前入库仓库后办理。')
    const selected = rows.value.filter(item => item.selected)
    if (!selected.length) throw new Error('请勾选本次进入当前仓库的采购明细')
    for (const item of selected) {
      if (item.warehouseId !== currentWarehouseId.value || !warehouses.value.some(warehouse => warehouse.id === item.warehouseId && warehouse.status === 0)) throw new Error(`${item.materialName}：明细入库仓库必须为当前可用仓库`)
      if (!isPositiveIntegerQuantity(item.receiveQty)) throw new Error(`${item.materialName}：采购入库数量必须为正整数，最多14位整数`)
      const sourceError = sourceUnavailableReason(item)
      if (sourceError) throw new Error(`${item.materialName}：${sourceError}`)
      if (toScaledQuantity(item.receiveQty) !== toScaledQuantity(item.qty)) throw new Error(`${item.materialName}：每条采购明细须按审批数量一次全量入库`)
    }
    busy.value = true; saving = true
    const data: PurchaseInbound = { warehouseId: currentWarehouseId.value, id: form.id, inboundNo: form.inboundNo.trim(), ownerType: sourceOwnerType.value, ...(isCompany.value ? {} : { projectId: form.projectId }), planApprovalId: form.planApprovalId, inboundDate: form.inboundDate, remark: form.remark, items: selected.map(item => ({ planItemId: item.id, qty: (toScaledQuantity(item.receiveQty) / 10000n).toString(), warehouseId: item.warehouseId })) }
    const result = await (form.id ? PurchaseInboundApi.update(data) : PurchaseInboundApi.create(data))
    if (current !== openSequence) return
    if (form.id ? result !== true : !/^[1-9]\d*$/.test(String(result))) throw new Error('保存未成功，请重试')
    message.success('采购入库草稿已保存')
    visible.value = false
    emit('success')
  } catch (cause) { if (current === openSequence) error.value = !saving && cause instanceof Error ? cause.message : '采购入库保存失败，已保留填写内容，请重试。' }
  finally { if (current === openSequence) busy.value = false }
}
defineExpose({ open })
</script>
<style scoped>
.inbound-form-shell, .inbound-form { display: grid; min-width: 0; max-width: 100%; gap: 16px; }
.inbound-form__section { min-width: 0; padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.inbound-form__section > header { display: flex; align-items: flex-start; gap: 12px; margin-bottom: 16px; }
.inbound-form__section > header > span { display: inline-flex; width: 30px; height: 30px; flex: 0 0 30px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-gold-700); background: var(--ui-gold-050); font-size: 12px; font-weight: 700; }
.inbound-form__section h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }
.inbound-form__section header p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.inbound-form-footer { display: flex; align-items: center; justify-content: space-between; gap: 16px; } .inbound-form-footer > span { color: var(--ui-text-secondary); font-size: 12px; } .inbound-form-footer > div { display: flex; gap: 10px; }
@media (max-width: 767px) { .inbound-form-footer { align-items: stretch; flex-direction: column; } .inbound-form-footer > div { justify-content: flex-end; } }

.purchase-form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 20px; }
p { color: var(--ui-text-secondary); font-size: 13px; }
@media (max-width: 640px) { .purchase-form-grid { grid-template-columns: 1fr; } }
</style>
