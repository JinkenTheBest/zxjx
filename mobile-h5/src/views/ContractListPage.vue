<template>
  <main class="page page-with-nav contract-list-page" data-motion="page-enter">
    <van-nav-bar fixed left-arrow title="合同管理" class="luxury-nav" @click-left="goBack(router)" />

    <header class="contract-hero" data-test="contract-workspace-hero">
      <div class="hero-copy">
        <p class="eyebrow">合同台账</p>
        <h1>合同与订单归集</h1>
        <p>集中维护合同资料与附件，订单收支仍在各自业务中独立核算。</p>
      </div>
      <button class="hero-action" type="button" data-test="contract-create-entry" @click="startCreate">
        <van-icon name="plus" aria-hidden="true" />
        新建合同
      </button>
      <div class="hero-track" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>

    <StatusCountCards :states="[{ value: 'active', label: '有效' }, { value: 'voided', label: '已作废' }]" :request="{ url: '/project/mobile/contract/page', params: contractCountParams }" :refresh-key="contractCountRefresh" />

    <van-form v-show="showContractForm" class="contract-form" data-test="contract-form" @submit="create">
      <div class="card-heading">
        <div>
          <span class="section-kicker">CONTRACT PROFILE</span>
          <h2>{{ editingContractId ? '编辑合同' : '新建合同' }}</h2>
          <p>{{ editingContractId ? '修改合同资料，已保存附件会继续保留。' : '填写合同基本资料并上传正式附件。' }}</p>
        </div>
        <button type="button" class="close-form" data-test="contract-edit-cancel" aria-label="关闭合同表单" :disabled="creating || attachmentField?.busy" @click="cancelEdit">
          <van-icon name="cross" />
        </button>
      </div>

      <div class="form-section">
        <h3><span>01</span> 基础信息</h3>
        <van-field v-model="form.contractNo" label="合同编号" maxlength="64" placeholder="请输入合同编号" required />
        <van-field v-model="form.remark" label="备注" type="textarea" rows="3" maxlength="500" show-word-limit placeholder="补充合同说明（选填）" />
      </div>

      <div class="form-section attachment-section" data-test="contract-attachment">
        <h3><span>02</span> 合同附件</h3>
        <FileUploadField
          ref="attachmentField"
          v-model="form.attachmentUrls"
          multiple
          label="合同附件"
          hint="可上传合同扫描件、补充协议或其它正式文件；失败项可单独重试。"
          :upload="uploadContractAttachment"
        />
      </div>

      <div class="form-section custom-section">
        <h3><span>03</span> 补充信息</h3>
        <CustomFieldsEditor ref="customFieldsEditor" v-model="form.customData" />
      </div>

      <p v-if="editLoading" class="inline-state" data-test="contract-edit-loading" role="status">正在读取合同详情…</p>
      <p v-if="editError" class="page-error" data-test="contract-edit-error" role="alert">
        {{ editError }}
        <button type="button" data-test="contract-edit-retry" data-size="44" @click="retryEdit">重试读取</button>
      </p>
      <p v-if="createError" class="page-error" data-test="create-error" role="alert">
        {{ createError }}
        <button v-if="!creating" type="button" data-test="contract-save-retry" data-size="44" @click="create">重试保存</button>
      </p>
      <div class="form-actions">
        <button type="button" class="secondary-button" :disabled="attachmentField?.busy" @click="cancelEdit">取消</button>
        <van-button native-type="submit" class="primary-button" :loading="creating" :disabled="creating || editLoading || attachmentField?.busy">
          {{ editingContractId ? '保存修改' : '创建合同' }}
        </van-button>
      </div>
    </van-form>

    <section class="filter-card" data-test="contract-filters" aria-labelledby="contract-filter-title">
      <div class="card-heading filter-heading">
        <div>
          <span class="section-kicker">REGISTRY</span>
          <h2 id="contract-filter-title" data-test="contract-filter-summary">合同筛选</h2>
          <p data-test="contract-list-summary">合同列表支持按编号和状态快速定位。</p>
        </div>
        <van-icon name="filter-o" aria-hidden="true" />
      </div>
      <van-field v-model="filters.contractNo" label="合同编号筛选" placeholder="输入合同编号" clearable />
      <label class="status-filter">
        <span>合同状态</span>
        <select v-model="filters.status" data-test="contract-status-filter">
          <option value="">全部状态</option>
          <option value="active">有效</option>
          <option value="voided">已作废</option>
        </select>
      </label>
      <div class="filter-actions">
        <button type="button" class="primary-button" data-test="contract-search" :disabled="requesting" @click="searchContracts">查询</button>
        <button type="button" class="secondary-button" data-test="contract-reset" :disabled="requesting" @click="resetContractFilters">重置</button>
      </div>
      <p v-if="requesting" class="filter-busy" data-test="contract-filter-busy" role="status">合同列表加载中，请稍候…</p>
    </section>

    <div class="list-heading">
      <div>
        <h2>合同台账</h2>
      </div>
      <span>{{ contracts.length }} / {{ total ?? '—' }}</span>
    </div>

    <section v-if="listError" class="page-error list-error" data-test="contracts-error" role="alert">
      <div><strong>合同列表读取失败</strong><p>{{ listError }}</p></div>
      <button data-test="contracts-retry" data-size="44" type="button" @click="retryContracts">重新加载</button>
    </section>
    <van-loading v-if="listLoading && !contracts.length" class="page-loading" color="#2878e8" vertical>读取合同</van-loading>
    <van-empty v-else-if="!contracts.length && !listError" data-test="contracts-empty" description="暂无符合条件的合同">
      <van-button class="primary-button empty-action" @click="startCreate">新建第一份合同</van-button>
    </van-empty>
    <van-list v-else-if="contracts.length" v-model:loading="listLoading" :finished="finished" finished-text="已加载全部合同" class="contract-list" @load="loadContracts">
      <article v-for="contract in contracts" :key="contract.id" class="contract-card" data-motion="pressable">
        <div class="contract-heading">
          <div class="contract-identity">
            <span class="contract-icon"><van-icon name="description" /></span>
            <div><span>合同编号</span><h3>{{ contract.contractNo }}</h3></div>
          </div>
          <span class="status-badge" :data-status="contract.status">{{ contract.status === 'active' ? '有效' : contract.status === 'voided' ? '已作废' : '未知状态' }}</span>
        </div>
        <p class="contract-remark">{{ contract.remark || '未填写备注' }}</p>
        <dl class="contract-meta">
          <div><dt>关联订单</dt> <dd>{{ contract.projectIds?.length || 0 }} 个</dd></div>
          <div><dt>合同附件</dt><dd>{{ contract.attachmentUrls?.length || 0 }} 份</dd></div>
        </dl>
        <FileUploadField
          v-if="contract.attachmentUrls?.length"
          :model-value="contract.attachmentUrls"
          label="合同附件"
          multiple
          readonly
        />
        <div class="card-actions">
          <van-button v-if="contract.status === 'active'" class="secondary-button" :loading="editLoading && editingContractId === contract.id" :disabled="creating || attachmentField?.busy" @click="openEdit(contract.id)">编辑合同</van-button>
          <van-button class="primary-button" @click="openDetail(contract.id)">查看合同</van-button>
        </div>
      </article>
    </van-list>

    <BottomTabs />
  </main>
</template>

<script setup lang="ts">
import { goBack } from '@/router/goBack'
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showFailToast, showSuccessToast } from 'vant'

import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import FileUploadField from '@/components/FileUploadField.vue'
import BottomTabs from '@/views/components/BottomTabs.vue'
import StatusCountCards from '@/components/StatusCountCards.vue'
import { normalizeLongId } from '@/api/mobileReport'
import {
  createContract,
  getContract,
  getContractPage,
  type Contract,
  type ContractLongId,
  updateContract,
  uploadContractAttachment
} from '@/api/mobileContract'

const router = useRouter()
const contracts = ref<Contract[]>([])
const contractCountParams = ref<Record<string, unknown>>({}), contractCountRefresh = ref(0)
const listLoading = ref(false)
const requesting = ref(false)
const finished = ref(false)
const creating = ref(false)
const listError = ref('')
const createError = ref('')
const showContractForm = ref(false)
const pageNo = ref(1)
const pageSize = 50
const total = ref<number | undefined>()
const editingContractId = ref<ContractLongId>()
const editReady = ref(false)
const editLoading = ref(false)
const editError = ref('')
const editRequestId = ref(0)
const saveRequestId = ref(0)
const lastListRequestWasReset = ref(false)
const filters = reactive<{ contractNo: string; status: '' | 'active' | 'voided' }>({
  contractNo: '',
  status: ''
})
interface FileUploadFieldExpose {
  readonly busy: boolean
  readonly valid: boolean
}

const attachmentField = ref<FileUploadFieldExpose>()
type CustomFieldsEditorExpose = { validate: () => boolean }
const customFieldsEditor = ref<CustomFieldsEditorExpose>()
const form = reactive<{
  contractNo: string
  remark: string
  attachmentUrls: string[]
  customData: Record<string, unknown>
}>({ contractNo: '', remark: '', attachmentUrls: [], customData: {} })

const errorMessage = (error: unknown) =>
  error instanceof Error && error.message ? error.message : '读取失败，请稍后重试'

const uniqueContracts = (items: Contract[], existing: Contract[] = []) => {
  const knownIds = new Set(existing.map((contract) => String(contract.id)))
  return items.filter((contract) => {
    const id = String(contract.id)
    if (knownIds.has(id)) return false
    knownIds.add(id)
    return true
  })
}

const loadEditContract = async (id: ContractLongId) => {
  if (attachmentField.value?.busy) return
  const normalizedId = normalizeLongId(id)
  if (!normalizedId) {
    editError.value = '合同 ID 无效，无法编辑'
    return
  }
  const requestId = ++editRequestId.value
  editingContractId.value = normalizedId
  showContractForm.value = true
  editReady.value = false
  clearContractForm()
  editLoading.value = true
  editError.value = ''
  createError.value = ''
  try {
    const contract = await getContract(normalizedId)
    if (requestId !== editRequestId.value) return
    form.contractNo = contract.contractNo
    form.remark = contract.remark || ''
    form.customData = { ...(contract.customData || {}) }
    form.attachmentUrls = contract.attachmentUrls ? [...contract.attachmentUrls] : []
    editReady.value = true
  } catch (error) {
    if (requestId === editRequestId.value) {
      editReady.value = false
      editError.value = errorMessage(error)
    }
  } finally {
    if (requestId === editRequestId.value) editLoading.value = false
  }
}

const openEdit = (id: ContractLongId) => {
  void loadEditContract(id)
}

const startCreate = () => {
  if (creating.value || attachmentField.value?.busy) return
  editRequestId.value += 1
  editingContractId.value = undefined
  editReady.value = false
  editLoading.value = false
  editError.value = ''
  createError.value = ''
  clearContractForm()
  showContractForm.value = true
}

const retryEdit = () => {
  if (editingContractId.value && !editLoading.value) void loadEditContract(editingContractId.value)
}

const clearContractForm = () => {
  form.contractNo = ''
  form.remark = ''
  form.attachmentUrls = []
  form.customData = {}
}

const cancelEdit = () => {
  if (creating.value || attachmentField.value?.busy) return
  editRequestId.value += 1
  editingContractId.value = undefined
  editReady.value = false
  editLoading.value = false
  editError.value = ''
  clearContractForm()
  showContractForm.value = false
}

const loadContracts = async (reset = false) => {
  if (requesting.value || (!reset && finished.value)) return
  lastListRequestWasReset.value = reset
  requesting.value = true
  listLoading.value = true
  const requestedPage = reset ? 1 : pageNo.value
  const query = {
    pageNo: requestedPage,
    pageSize,
    ...(filters.contractNo.trim() ? { contractNo: filters.contractNo.trim() } : {}),
    ...(filters.status ? { status: filters.status } : {})
  }
  try {
    const page = await getContractPage(query)
    const items = page.list ?? page.records ?? []
    const nextContracts = reset
      ? uniqueContracts(items)
      : contracts.value.concat(uniqueContracts(items, contracts.value))
    const nextTotal = typeof page.total === 'number' ? page.total : undefined
    const nextFinished = nextTotal !== undefined
      ? nextContracts.length >= nextTotal
      : items.length < pageSize
    contracts.value = nextContracts
    if (reset) {
      contractCountParams.value = { contractNo: query.contractNo }
      contractCountRefresh.value++
    }
    total.value = nextTotal
    finished.value = nextFinished
    pageNo.value = requestedPage + 1
    listError.value = ''
  } catch (error) {
    listError.value = errorMessage(error)
    if (!reset) finished.value = true
  } finally {
    requesting.value = false
    listLoading.value = false
  }
}

const retryContracts = () => {
  if (requesting.value) return
  const reset = lastListRequestWasReset.value
  if (!reset) finished.value = false
  listError.value = ''
  void loadContracts(reset)
}

const searchContracts = () => {
  if (requesting.value) return
  void loadContracts(true)
}

const resetContractFilters = () => {
  if (requesting.value) return
  filters.contractNo = ''
  filters.status = ''
  void loadContracts(true)
}

const create = async () => {
  if (creating.value) return
  if (editingContractId.value && !editReady.value) {
    createError.value = editError.value ? '合同详情加载失败，请先重试' : '合同详情加载中，请稍候'
    return
  }
  if (!form.contractNo.trim()) {
    showFailToast('请输入合同编号')
    return
  }
  if (customFieldsEditor.value && !customFieldsEditor.value.validate()) {
    createError.value = '请先修正自定义字段后再保存'
    return
  }
  if (attachmentField.value?.busy) {
    createError.value = '附件仍在上传，请稍候'
    return
  }
  if (!attachmentField.value?.valid) {
    createError.value = '附件上传失败，请重试或移除附件'
    return
  }
  creating.value = true
  createError.value = ''
  const requestId = ++saveRequestId.value
  const editingId = editingContractId.value
  const payload = {
    contractNo: form.contractNo.trim(),
    attachmentUrls: [...form.attachmentUrls],
    remark: form.remark.trim(),
    ...(Object.keys(form.customData).length ? { customData: { ...form.customData } } : {})
  }
  try {
    if (editingId) await updateContract(editingId, payload)
    else await createContract(payload)
    if (requestId !== saveRequestId.value) return
    editingContractId.value = undefined
    editReady.value = false
    editError.value = ''
    clearContractForm()
    showContractForm.value = false
    showSuccessToast(editingId ? '合同已更新' : '合同已创建')
    await loadContracts(true)
  } catch (error) {
    if (requestId === saveRequestId.value) createError.value = errorMessage(error)
  } finally {
    if (requestId === saveRequestId.value) creating.value = false
  }
}

const openDetail = (id: ContractLongId) => router.push({ path: '/contracts/detail', query: { id } })

onMounted(() => {
  void loadContracts(true)
})
</script>

<style scoped>
.contract-list-page {
  padding-right: 18px;
  padding-left: 18px;
  background: linear-gradient(180deg, #f8fbff 0%, var(--ui-canvas) 48%, #edf3fa 100%);
}

.contract-list-page :deep(.van-nav-bar__arrow) {
  color: var(--ui-navy-900);
}

.contract-hero {
  position: relative;
  overflow: hidden;
  padding: 18px 16px 15px;
  border: 1px solid rgb(14 42 82 / 10%);
  border-radius: var(--ui-radius-lg);
  color: var(--ui-text);
  background: rgb(255 255 255 / 98%);
  box-shadow: var(--ui-shadow-card);
}

.contract-hero::before {
  position: absolute;
  top: 0;
  right: 0;
  left: 0;
  height: 3px;
  background: linear-gradient(90deg, var(--ui-gold-600), rgb(230 185 92 / 0%));
  content: '';
}

.hero-copy {
  position: relative;
  z-index: 1;
  max-width: 310px;
}

.hero-copy .eyebrow,
.hero-copy h1,
.hero-copy p {
  margin: 0;
}

.hero-copy .eyebrow {
  color: var(--ui-gold-700);
  font-size: 11px;
  letter-spacing: 0.12em;
}

.hero-copy h1 {
  margin-top: 8px;
  font-size: 27px;
  line-height: 1.22;
  letter-spacing: -0.02em;
}

.hero-copy > p:last-child {
  margin-top: 10px;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.65;
}

.hero-action {
  position: relative;
  margin-top: 15px;
  z-index: 2;
  display: inline-flex;
  min-height: 48px;
  align-items: center;
  gap: 7px;
  padding: 0 16px;
  border: 1px solid var(--ui-blue-600);
  border-radius: var(--ui-radius-sm);
  color: #fff;
  background: var(--ui-blue-600);
  box-shadow: 0 7px 14px rgb(40 120 232 / 17%);
  font: inherit;
  font-size: 13px;
  font-weight: 800;
}

.hero-track {
  display: none;
}

.hero-track i {
  position: absolute;
  top: -4px;
  width: 8px;
  height: 8px;
  border: 2px solid var(--ui-gold-400);
  border-radius: 50%;
  background: var(--ui-navy-800);
}

.hero-track i:nth-child(1) { left: 0; }
.hero-track i:nth-child(2) { left: 52%; }
.hero-track i:nth-child(3) { right: 0; }

.summary-strip {
  position: relative;
  z-index: 2;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  margin: 12px 0 16px;
  overflow: hidden;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.summary-strip > div {
  min-width: 0;
  padding: 12px 10px;
  text-align: center;
}

.summary-strip > div + div {
  border-left: 1px solid var(--ui-border);
}

.summary-strip span,
.summary-strip strong {
  display: block;
}

.summary-strip span {
  color: var(--ui-text-secondary);
  font-size: 11px;
}

.summary-strip strong {
  margin-top: 4px;
  color: var(--ui-text);
  font-family: var(--ui-font-number);
  font-size: 21px;
}

.contract-form,
.filter-card {
  margin-bottom: 16px;
  overflow: hidden;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.contract-form {
  animation: form-enter var(--ui-motion-base) var(--ui-ease-out) both;
}

@keyframes form-enter {
  from { opacity: 0; transform: translateY(10px); }
  to { opacity: 1; transform: translateY(0); }
}

.card-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
  padding: 16px;
  border-bottom: 1px solid var(--ui-border);
  background: linear-gradient(180deg, #fff, #f8fbff);
}

.card-heading h2,
.card-heading p {
  margin: 0;
}

.card-heading h2 {
  margin-top: 3px;
  color: var(--ui-text);
  font-size: 18px;
  line-height: 1.3;
}

.card-heading p {
  margin-top: 5px;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.55;
}

.section-kicker {
  color: var(--ui-gold-700);
  font-size: 10px;
  font-weight: 800;
  letter-spacing: 0.12em;
}

.close-form {
  display: grid;
  width: 44px;
  height: 44px;
  flex: 0 0 44px;
  place-items: center;
  border: 1px solid var(--ui-border);
  border-radius: 50%;
  color: var(--ui-text-secondary);
  background: var(--ui-surface);
  font-size: 19px;
}

.form-section {
  padding: 16px;
  border-bottom: 1px solid var(--ui-border);
}

.form-section h3 {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0 0 12px;
  color: var(--ui-text);
  font-size: 15px;
}

.form-section h3 span {
  color: var(--ui-gold-700);
  font-family: var(--ui-font-number);
  font-size: 11px;
}

.contract-form :deep(.van-cell),
.filter-card :deep(.van-cell) {
  min-height: 52px;
  padding-right: 0;
  padding-left: 0;
  border-bottom: 1px solid var(--ui-border);
}

.contract-form :deep(.van-field__label),
.filter-card :deep(.van-field__label) {
  color: var(--ui-text);
  font-weight: 650;
}

.contract-form :deep(.van-field__control),
.filter-card :deep(.van-field__control) {
  min-height: 32px;
  color: var(--ui-text);
  font-size: 16px;
}

.custom-section :deep(.custom-fields-editor) {
  padding: 0;
  border: 0;
  border-radius: 0;
  box-shadow: none;
}

.custom-section {
  --ui-primary: var(--ui-blue-600);
}

.inline-state {
  margin: 14px 16px 0;
  color: var(--ui-text-secondary);
  font-size: 13px;
}

.form-actions,
.filter-actions,
.card-actions {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.form-actions {
  padding: 14px 16px calc(14px + env(safe-area-inset-bottom));
  background: var(--ui-surface);
}

.primary-button,
.secondary-button {
  min-height: 48px;
  border-radius: 10px;
  font: inherit;
  font-weight: 800;
}

.primary-button {
  border: 0;
  color: #fff;
  background: linear-gradient(135deg, var(--ui-blue-500), var(--ui-blue-600));
  box-shadow: 0 9px 18px rgb(40 120 232 / 20%);
}

.secondary-button {
  border: 1px solid rgb(40 120 232 / 28%);
  color: var(--ui-blue-600);
  background: var(--ui-surface);
}

.primary-button:disabled,
.secondary-button:disabled {
  opacity: 0.5;
}

.filter-card {
  padding-bottom: 14px;
}

.filter-heading {
  align-items: center;
}

.filter-heading > .van-icon {
  color: var(--ui-blue-600);
  font-size: 22px;
}

.filter-card :deep(.van-cell),
.status-filter,
.filter-actions,
.filter-busy {
  margin-right: 16px;
  margin-left: 16px;
}

.status-filter {
  display: flex;
  min-height: 52px;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  border-bottom: 1px solid var(--ui-border);
  color: var(--ui-text);
  font-size: 14px;
  font-weight: 650;
}

.status-filter select {
  min-width: 132px;
  min-height: 44px;
  padding: 0 12px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-sm);
  color: var(--ui-text);
  background: var(--ui-canvas);
  font: inherit;
}

.filter-actions {
  margin-top: 14px;
}

.filter-busy {
  margin-top: 10px;
  margin-bottom: 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.list-heading {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 12px;
  margin: 22px 2px 12px;
}

.list-heading h2,
.list-heading p {
  margin: 0;
}

.list-heading h2 {
  color: var(--ui-text);
  font-size: 18px;
}

.list-heading > span {
  color: var(--ui-text-secondary);
  font-family: var(--ui-font-number);
  font-size: 12px;
}

.page-loading {
  margin: 44px 0;
}

.contract-list {
  display: grid;
  gap: 12px;
}

.contract-card {
  padding: 16px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.contract-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.contract-identity {
  display: flex;
  min-width: 0;
  align-items: center;
  gap: 11px;
}

.contract-icon {
  display: grid;
  width: 44px;
  height: 44px;
  flex: 0 0 44px;
  place-items: center;
  border-radius: 14px;
  color: var(--ui-blue-600);
  background: rgb(40 120 232 / 9%);
  font-size: 22px;
}

.contract-identity span,
.contract-identity h3 {
  margin: 0;
}

.contract-identity > div > span {
  color: var(--ui-text-secondary);
  font-size: 11px;
}

.contract-identity h3 {
  margin-top: 3px;
  overflow-wrap: anywhere;
  color: var(--ui-text);
  font-size: 16px;
  line-height: 1.35;
}

.status-badge {
  flex: 0 0 auto;
  padding: 5px 9px;
  border-radius: 999px;
  color: var(--ui-success);
  background: rgb(31 157 106 / 10%);
  font-size: 11px;
  font-weight: 800;
}

.status-badge[data-status='voided'] {
  color: var(--ui-text-secondary);
  background: var(--ui-canvas);
}

.contract-remark {
  margin: 13px 0 0;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.6;
}

.contract-meta {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  margin: 14px 0 0;
  overflow: hidden;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-canvas);
}

.contract-meta > div {
  min-width: 0;
  padding: 10px 8px;
  text-align: center;
}

.contract-meta > div + div {
  border-left: 1px solid var(--ui-border);
}

.contract-meta dt {
  color: var(--ui-text-secondary);
  font-size: 10px;
}

.contract-meta dd {
  margin: 4px 0 0;
  overflow-wrap: anywhere;
  color: var(--ui-text);
  font-family: var(--ui-font-number);
  font-size: 12px;
  font-weight: 700;
}

.card-actions {
  margin-top: 14px;
}

.page-error {
  display: grid;
  gap: 10px;
  margin: 14px 16px 0;
  padding: 12px;
  border: 1px solid rgb(227 73 73 / 34%);
  border-radius: var(--ui-radius-md);
  color: var(--ui-danger);
  background: rgb(227 73 73 / 5%);
  font-size: 13px;
  line-height: 1.55;
}

.page-error p {
  margin: 4px 0 0;
}

.page-error button {
  min-height: 44px;
  padding: 0 13px;
  border: 1px solid currentColor;
  border-radius: var(--ui-radius-sm);
  color: inherit;
  background: transparent;
  font: inherit;
  font-weight: 700;
}

.list-error {
  margin: 0 0 12px;
}

.empty-action {
  min-width: 168px;
  margin-top: 12px;
}

@media (max-width: 359px) {
  .summary-strip {
    grid-template-columns: 1fr;
  }

  .summary-strip > div + div {
    border-top: 1px solid var(--ui-border);
    border-left: 0;
  }

  .contract-meta {
    grid-template-columns: 1fr;
  }

  .contract-meta > div + div {
    border-top: 1px solid var(--ui-border);
    border-left: 0;
  }

  .card-heading {
    align-items: stretch;
    flex-direction: column;
  }

  .form-actions,
  .filter-actions,
  .card-actions {
    grid-template-columns: 1fr;
  }
}

@media (min-width: 430px) {
  .contract-list-page {
    padding-right: 18px;
    padding-left: 18px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .contract-form {
    animation: none;
  }
}
</style>
