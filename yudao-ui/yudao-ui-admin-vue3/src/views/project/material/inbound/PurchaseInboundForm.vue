<template>
  <Dialog v-model="visible" :title="form.id ? '编辑采购入库草稿' : '新增采购入库'" class="inbound-form-dialog" width="min(1180px, calc(100vw - 32px))" :close-on-click-modal="!busy" :close-on-press-escape="!busy" :before-close="beforeClose">
    <div v-loading="busy" class="inbound-form-shell">
      <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mb-16px" />
      <el-button v-if="loadFailed" class="mb-16px" @click="open(editId)">重新加载</el-button>
      <el-form class="inbound-form" label-position="top" :disabled="busy || loadFailed">
        <section class="inbound-form__section"><header><span>01</span><div><h3>入库主体</h3><p>选择采购审批和其中的项目，填写本次入库日期。</p></div></header><div class="purchase-form-grid">
          <el-form-item label="入库单号" required><el-input v-model="form.inboundNo" maxlength="64" placeholder="请输入入库单号" /></el-form-item>
          <el-form-item label="采购审批" required><PurchasePlanSelect v-model="form.planApprovalId" @update:model-value="changePlan" /></el-form-item>
          <el-form-item label="项目" required><el-select v-model="form.projectId" :disabled="!form.planApprovalId || projectsLoading" :loading="projectsLoading" placeholder="请选择采购审批中的项目" @update:model-value="loadCapacity()"><el-option v-for="project in projects" :key="project.id" :value="String(project.id)" :label="project.projectName" /></el-select><el-button v-if="projectError" link type="danger" @click="loadProjects()">{{ projectError }}，点击重试</el-button></el-form-item>
          <el-form-item label="入库日期" required><el-date-picker v-model="form.inboundDate" type="date" value-format="YYYY-MM-DD" class="!w-100%" /></el-form-item>
        </div>
        </section>
        <section class="inbound-form__section"><header><span>02</span><div><h3>采购入库明细</h3><p>从默认仓库入库。物料、数量和单价沿用所选项目的采购审批明细，一次完整入库。</p></div></header>
        <el-alert v-if="capacityError" :title="capacityError" type="error" :closable="false" class="mb-12px" /><el-button v-if="capacityError" @click="loadCapacity()">重新加载采购明细</el-button>
        <el-table v-loading="capacityLoading" :data="rows" border empty-text="选择采购审批后显示物料明细">
          <el-table-column label="项目" prop="projectName" min-width="160" />
          <el-table-column label="物料" prop="materialName" min-width="180" />
          <el-table-column label="单位" prop="unit" width="70" />
          <el-table-column label="审批数量" min-width="100"><template #default="{ row }">{{ formatDecimalDisplay(row.qty) }}</template></el-table-column>
          <el-table-column label="单价（元）" min-width="100"><template #default="{ row }">{{ formatDecimalDisplay(row.unitPrice) }}</template></el-table-column>
          <el-table-column label="本次入库数量" min-width="160"><template #default="{ row }">{{ formatDecimalDisplay(row.receiveQty) }}</template></el-table-column>
        </el-table>
        </section>
        <section class="inbound-form__section"><header><span>03</span><div><h3>补充信息</h3><p>按需填写本次到货说明。</p></div></header>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" maxlength="500" :rows="3" /></el-form-item>
        </section>
      </el-form>
    </div>
    <template #footer><div class="inbound-form-footer"><span>保存草稿不会改变库存；可从列表确认入库。</span><div><el-button :disabled="busy" @click="visible = false">取消</el-button><el-button type="primary" :loading="busy" :disabled="loadFailed || capacityLoading || !!capacityError || projectsLoading || !!projectError" @click="save">保存草稿</el-button></div></div></template>
  </Dialog>
</template>
<script setup lang="ts">
import { PurchaseInboundApi, type PurchaseInbound, type PurchaseCapacity } from '@/api/project/purchaseInbound'
import PurchasePlanSelect from './PurchasePlanSelect.vue'
import { formatDecimalDisplay } from '@/utils/numberDisplay'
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
const form = reactive<PurchaseInbound>({ inboundNo: '', projectId: '', planApprovalId: '', inboundDate: '', remark: '', items: [] })
const projects = ref<{ id: string; projectName: string }[]>([])
const projectsLoading = ref(false)
const projectError = ref('')
let projectSequence = 0
const rows = ref<(PurchaseCapacity & { receiveQty: string })[]>([])
let sequence = 0
const beforeClose = (done: () => void) => { if (!busy.value) done() }
const loadProjects = async () => {
  const current = ++projectSequence
  projects.value = []
  projectError.value = ''
  if (!form.planApprovalId) { projectsLoading.value = false; return }
  projectsLoading.value = true
  try {
    const data = await PurchaseInboundApi.planProjects(form.planApprovalId)
    if (current !== projectSequence) return
    projects.value = data
  } catch { if (current === projectSequence) projectError.value = '项目加载失败' }
  finally { if (current === projectSequence) projectsLoading.value = false }
}
const changePlan = () => {
  form.projectId = ''; form.items = []; rows.value = []; sequence++; capacityLoading.value = false; capacityError.value = ''
  void loadProjects()
}
const loadCapacity = async () => {
  const current = ++sequence
  rows.value = []
  capacityError.value = ''
  if (!form.planApprovalId || !form.projectId) { capacityLoading.value = false; return }
  capacityLoading.value = true
  try {
    const data = await PurchaseInboundApi.planItems(form.planApprovalId, form.projectId)
    if (current !== sequence) return
    rows.value = data.map(item => ({ ...item, id: String(item.id), receiveQty: String(item.qty) }))
  } catch { if (current === sequence) capacityError.value = '采购明细加载失败，请重试' }
  finally { if (current === sequence) capacityLoading.value = false }
}
const open = async (id?: string) => {
  sequence++
  capacityLoading.value = false
  projectSequence++; projects.value = []; projectsLoading.value = false; projectError.value = ''
  editId.value = id
  error.value = ''
  loadFailed.value = false
  capacityError.value = ''
  rows.value = []
  Object.assign(form, { id: undefined, inboundNo: '', projectId: '', planApprovalId: '', inboundDate: formatDisplayDate(new Date(), ''), remark: '', items: [] })
  visible.value = true
  if (!id) return
  busy.value = true
  try {
    const data = await PurchaseInboundApi.get(id)
    if (data.status !== 'draft') throw new Error('只有草稿可以编辑')
    Object.assign(form, data, { id: String(data.id), projectId: data.projectId == null ? '' : String(data.projectId), planApprovalId: String(data.planApprovalId), inboundDate: formatDisplayDate(data.inboundDate, '') })
    await loadProjects()
    await loadCapacity()
  } catch { loadFailed.value = true; error.value = '采购入库草稿加载失败，请重新加载' }
  finally { busy.value = false }
}
const save = async () => {
  if (busy.value || loadFailed.value || capacityLoading.value || capacityError.value || projectsLoading.value || projectError.value) return
  error.value = ''
  if (!form.inboundNo.trim() || !form.planApprovalId || !form.projectId || !form.inboundDate) { error.value = '请填写入库单号、采购审批、项目和入库日期'; return }
  try {
    const selected = rows.value.filter(item => String(item.receiveQty).trim() !== '')
    if (!selected.length) throw new Error('采购审批没有可入库物料明细')
    for (const item of selected) {
      if (!/^\d{1,14}(\.\d{1,4})?$/.test(item.receiveQty) || toScaledQuantity(item.receiveQty) <= 0n) throw new Error(`${item.materialName}：入库数量必须大于 0，最多 4 位小数`)
      if (toScaledQuantity(item.receiveQty) > toScaledQuantity(item.remainingQty)) throw new Error(`${item.materialName}：本次入库数量超过剩余可入库数量 ${formatDecimalDisplay(item.remainingQty)}`)
    }
    busy.value = true
    const data: PurchaseInbound = { id: form.id, inboundNo: form.inboundNo.trim(), projectId: form.projectId, planApprovalId: form.planApprovalId, inboundDate: form.inboundDate, remark: form.remark, items: selected.map(item => ({ planItemId: item.id, qty: item.receiveQty })) }
    const result = await (form.id ? PurchaseInboundApi.update(data) : PurchaseInboundApi.create(data))
    if (form.id ? result !== true : !/^[1-9]\d*$/.test(String(result))) throw new Error('保存未成功，请重试')
    message.success('采购入库草稿已保存')
    visible.value = false
    emit('success')
  } catch (cause) { error.value = cause instanceof Error ? cause.message : '采购入库保存失败，请根据提示重试' }
  finally { busy.value = false }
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
