<template>
  <main class="page page-with-nav acceptance-inbound-page" data-motion="page-enter">
    <van-nav-bar fixed left-arrow title="验收批次入库" class="luxury-nav inbound-nav" @click-left="goBack(router)" />

    <header class="inbound-hero" data-testid="inbound-hero">
      <div class="inbound-hero__heading">
        <p class="eyebrow">Acceptance inbound</p>
        <span class="hero-status" :data-state="confirmedInboundId ? 'confirmed' : pendingConfirmInboundId ? 'pending' : 'ready'">
          {{ confirmedInboundId ? '确认完成' : pendingConfirmInboundId ? '待确认' : '待登记' }}
        </span>
      </div>
      <h1 class="headline">{{ projectName }}</h1>
      <p class="project-reference">
        <span>项目名称</span>
        <strong>{{ projectName }}</strong>
      </p>
      <p class="supporting">从已验收批次登记成品入库。创建入库单不会改变库存，确认成功后库存才会增加。</p>
      <div class="hero-trace" aria-hidden="true"><span></span><span></span><span></span></div>
    </header>

    <ProductInboundConfirmation v-if="confirmedInboundId" :inbound-id="confirmedInboundId" />

    <ol v-if="!confirmedInboundId" class="workflow-card" aria-label="验收入库流程">
      <li :class="{ 'is-active': !selectedCapacity, 'is-complete': Boolean(selectedCapacity) }">
        <span class="workflow-index">1</span>
        <span class="workflow-copy"><strong>选择批次</strong><small>核对容量</small></span>
      </li>
      <li :class="{ 'is-active': Boolean(selectedCapacity) && !pendingConfirmInboundId, 'is-complete': Boolean(pendingConfirmInboundId) }">
        <span class="workflow-index">2</span>
        <span class="workflow-copy"><strong>登记入库</strong><small>创建单据</small></span>
      </li>
      <li :class="{ 'is-active': Boolean(pendingConfirmInboundId) }">
        <span class="workflow-index">3</span>
        <span class="workflow-copy"><strong>确认库存</strong><small>产生库存</small></span>
      </li>
    </ol>

    <section v-if="!confirmedInboundId" class="workspace-section" aria-labelledby="capacity-heading">
      <header class="section-heading">
        <div>
          <p class="section-kicker">验收来源</p>
          <h2 id="capacity-heading">选择可入库批次</h2>
        </div>
        <span v-if="!loading && !capacityError" class="section-count">{{ capacities.length }} 个批次</span>
      </header>

      <van-loading v-if="loading" class="page-loading" color="#2878e8" vertical>读取可入库批次</van-loading>

      <section v-else-if="capacityError" class="state-card failure-card" data-testid="inbound-capacity-error" role="alert">
        <span class="state-symbol" aria-hidden="true">!</span>
        <div class="state-copy">
          <strong>批次读取失败</strong>
          <p>{{ capacityError }}</p>
        </div>
        <button
          type="button"
          class="secondary-action touch-target state-action"
          aria-label="重试读取入库批次"
          :disabled="loading"
          @click="retryCapacities"
        >重新读取</button>
      </section>

      <template v-else>
        <section v-if="capacities.length" class="capacity-list" data-testid="inbound-capacity-summary" aria-label="可入库验收批次">
          <button
            v-for="item in capacities"
            :key="acceptanceRecordId(item) || String(item.acceptanceRecordId)"
            type="button"
            class="capacity-card"
            :class="{ selected: selectedId === acceptanceRecordId(item) }"
            :disabled="!isPositiveDecimal(item.availableQty)"
            :aria-pressed="selectedId === acceptanceRecordId(item)"
            @click="selectedId = acceptanceRecordId(item) || undefined"
          >
            <span class="capacity-heading">
              <span class="capacity-title">
                <strong>{{ item.acceptanceNo }}</strong>
                <small v-if="item.acceptanceDate">验收日期 {{ displayDate(item.acceptanceDate) }}</small>
              </span>
              <van-tag
                class="capacity-status"
                :color="isPositiveDecimal(item.availableQty) ? '#e7f7ef' : '#eef1f5'"
                :text-color="isPositiveDecimal(item.availableQty) ? '#1f825a' : '#75859a'"
              >{{ isPositiveDecimal(item.availableQty) ? '可入库' : '已入完' }}</van-tag>
            </span>
            <span class="capacity-metrics">
              <span><small>合格数量</small> <strong>{{ formatQty(item.qualifiedQty) }}</strong></span>
              <span><small>已入库</small> <strong>{{ formatQty(item.inboundQty) }}</strong></span>
              <span class="available-metric"><small>可入库</small> <strong>{{ formatQty(item.availableQty) }}</strong></span>
            </span>
            <span class="capacity-selection" aria-hidden="true"></span>
          </button>
        </section>

        <section v-else class="state-card empty-state" data-testid="inbound-empty-state" role="status">
          <span class="empty-mark" aria-hidden="true"></span>
          <div class="state-copy">
            <strong>暂无可入库的验收批次</strong>
            <p>验收通过且仍有可用数量的批次会显示在这里。</p>
          </div>
        </section>
      </template>
    </section>

    <van-form v-if="selectedCapacity && !confirmedInboundId" class="inbound-form" @submit="submit">
      <section class="form-card form-intro-card">
        <header class="form-card__header">
          <div>
            <p class="section-kicker">入库登记</p>
            <h2>填写本次入库</h2>
          </div>
          <span class="form-step">第 2 步</span>
        </header>
        <div class="selected-source">
          <span class="selected-source__label">已选验收批次</span>
          <strong>{{ selectedCapacity.acceptanceNo }}</strong>
          <span>最多可入库 <b>{{ formatQty(selectedCapacity.availableQty) }}</b></span>
        </div>
      </section>

      <fieldset class="form-card field-section" :disabled="Boolean(pendingConfirmInboundId)">
        <legend><span>01</span> 单据信息</legend>
        <van-field v-model="form.inboundNo" label="入库单号" maxlength="64" placeholder="请输入入库单号" />
        <van-field v-model="form.inboundDate" label="入库日期" type="date" />
        <van-field v-model="form.deliveryUnit" label="送货单位" maxlength="100" placeholder="请输入送货单位" />
      </fieldset>

      <fieldset class="form-card field-section" :disabled="Boolean(pendingConfirmInboundId)">
        <legend><span>02</span> 成品明细</legend>
        <van-field v-model="form.productName" label="成品名称" maxlength="100" placeholder="请输入成品名称" />
        <van-field v-model="form.materialId" label="物料 ID" type="text" inputmode="numeric" placeholder="请输入物料 ID" />
        <van-field v-model="form.specModel" label="规格型号" maxlength="100" placeholder="请输入规格型号" />
        <van-field v-model="form.unit" label="单位" maxlength="32" placeholder="例如：件、台" />
        <van-field v-model="form.qty" label="入库数量" type="number" inputmode="decimal" placeholder="请输入本次入库数量" />
      </fieldset>

      <fieldset class="form-card field-section" :disabled="Boolean(pendingConfirmInboundId)">
        <legend><span>03</span> 仓储信息</legend>
      </fieldset>

      <fieldset class="form-card field-section" :disabled="Boolean(pendingConfirmInboundId)">
        <legend><span>04</span> 备注</legend>
        <van-field
          v-model="form.remark"
          label="备注"
          type="textarea"
          rows="3"
          maxlength="500"
          show-word-limit
          placeholder="填写本次入库的补充说明"
        />
      </fieldset>

      <fieldset class="form-card field-section" :disabled="Boolean(pendingConfirmInboundId)">
        <legend><span>05</span> 自定义字段</legend>
        <CustomFieldsEditor
          ref="customFieldsEditor"
          v-model="form.customData"
        />
      </fieldset>

      <p class="consequence-note" data-testid="inbound-consequence">
        <span aria-hidden="true">!</span>
        提交后将立即确认入库。确认成功后库存增加，不能通过重复提交抵消。
      </p>

      <section v-if="submitError" class="state-card failure-card submit-error" data-testid="inbound-submit-error" role="alert">
        <span class="state-symbol" aria-hidden="true">!</span>
        <div class="state-copy">
          <span class="error-kicker">{{ pendingConfirmInboundId ? '入库单已创建 · 待确认' : '本次登记未完成' }}</span>
          <strong>{{ submitError }}</strong>
          <p v-if="pendingConfirmInboundId">
            入库单 {{ form.inboundNo }} 已保存。继续操作只会重试确认，不会重复创建入库单。
          </p>
          <p v-else>已填写内容仍保留，可检查网络后重新提交。</p>
        </div>
        <button
          type="button"
          class="secondary-action touch-target state-action"
          data-testid="inbound-submit-retry"
          :disabled="submitting"
          @click="retrySubmit"
        >{{ pendingConfirmInboundId ? '继续确认入库' : '重试提交' }}</button>
      </section>

      <footer class="inbound-action-bar">
        <div class="action-summary">
          <span>{{ pendingConfirmInboundId ? '当前状态' : '库存影响' }}</span>
          <strong>{{ pendingConfirmInboundId ? '已创建，等待确认' : '确认成功后增加库存' }}</strong>
        </div>
        <van-button block native-type="submit" class="primary-action submit-button touch-target" :loading="submitting">
          {{ pendingConfirmInboundId ? '继续确认入库' : '创建并确认入库' }}
        </van-button>
      </footer>
    </van-form>
  </main>
</template>

<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showFailToast, showSuccessToast } from 'vant'

import {
  confirmProductInbound,
  createProductInbound,
  getAcceptanceInboundCapacity,
  type AcceptanceInboundCapacity
} from '@/api/mobileAcceptance'
import { normalizeLongId } from '@/api/mobileReport'
import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import ProductInboundConfirmation from '@/components/ProductInboundConfirmation.vue'
import { confirmProjectAction } from '@/utils/confirmProjectAction'
import { formatDisplayDate } from '@/utils/dateDisplay'

interface CustomFieldsEditorHandle {
  readonly isValid: boolean
  validate: () => boolean
}

const route = useRoute()
const router = useRouter()
const projectId = computed(() => normalizeLongId(route.query.projectId))
const projectName = computed(() => capacities.value[0]?.projectName || String(route.query.projectName || '项目名称不可用'))
const capacities = ref<AcceptanceInboundCapacity[]>([])
const selectedId = ref<string>()
const loading = ref(false)
const capacityError = ref('')
const submitting = ref(false)
const submitError = ref('')
const pendingConfirmInboundId = ref<string | null>(null)
const confirmedInboundId = ref<string | null>(null)
const customFieldsEditor = ref<CustomFieldsEditorHandle | null>(null)
const form = reactive({
  inboundNo: '',
  inboundDate: new Date().toISOString().slice(0, 10),
  materialId: '',
  productName: '',
  specModel: '',
  unit: '',
  qty: '',
  deliveryUnit: '',
  warehouseCode: 'default',
  warehouseName: '默认仓库',
  remark: '',
  customData: {} as Record<string, unknown>
})

const acceptanceRecordId = (item: AcceptanceInboundCapacity) => normalizeLongId(item.acceptanceRecordId)
const selectedCapacity = computed(() => capacities.value.find((item) => acceptanceRecordId(item) === selectedId.value))

const decimalPattern = /^\d{1,14}(?:\.\d{1,4})?$/

const decimalParts = (value: string) => {
  const [integerPart, fractionPart = ''] = value.split('.')
  const integer = integerPart.replace(/^0+(?=\d)/, '')
  const fraction = fractionPart.replace(/0+$/, '')
  return { integer, fraction }
}

const compareDecimal = (left: string, right: string) => {
  const leftParts = decimalParts(left)
  const rightParts = decimalParts(right)
  if (leftParts.integer.length !== rightParts.integer.length) {
    return leftParts.integer.length > rightParts.integer.length ? 1 : -1
  }
  if (leftParts.integer !== rightParts.integer) return leftParts.integer > rightParts.integer ? 1 : -1
  const fractionLength = Math.max(leftParts.fraction.length, rightParts.fraction.length)
  const leftFraction = leftParts.fraction.padEnd(fractionLength, '0')
  const rightFraction = rightParts.fraction.padEnd(fractionLength, '0')
  if (leftFraction === rightFraction) return 0
  return leftFraction > rightFraction ? 1 : -1
}

const isPositiveDecimal = (value: string) => decimalPattern.test(value) && compareDecimal(value, '0') > 0

const loadCapacities = async () => {
  const currentProjectId = projectId.value
  if (!currentProjectId) {
    showFailToast('缺少订单信息')
    return
  }
  capacityError.value = ''
  loading.value = true
  try {
    capacities.value = await getAcceptanceInboundCapacity(currentProjectId)
    const firstAvailable = capacities.value.find((item) => isPositiveDecimal(item.availableQty))
    selectedId.value = firstAvailable ? acceptanceRecordId(firstAvailable) || undefined : undefined
  } catch {
    capacityError.value = '入库批次加载失败，请重试'
  } finally {
    loading.value = false
  }
}

const retryCapacities = () => {
  if (loading.value) return
  void loadCapacities()
}

const errorMessage = (reason: unknown) => reason instanceof Error && reason.message ? reason.message : '入库登记失败，请重试'

const submit = async () => {
  if (submitting.value || confirmedInboundId.value) return
  if (pendingConfirmInboundId.value) {
    void confirmPendingInbound()
    return
  }
  if (customFieldsEditor.value?.validate() !== true) return
  submitting.value = true
  submitError.value = ''
  try {
    const currentProjectId = projectId.value
    if (!currentProjectId) {
      showFailToast('缺少订单信息')
      return
    }
    const capacity = selectedCapacity.value
    if (!capacity) {
      showFailToast('请选择可入库的验收批次')
      return
    }
    const qty = form.qty.trim()
    if (!isPositiveDecimal(qty)) {
      showFailToast('入库数量必须大于零')
      return
    }
    if (compareDecimal(qty, capacity.availableQty) > 0) {
      showFailToast('入库数量不能超过该验收批次可入库数量')
      return
    }
    if (!form.inboundNo.trim()) {
      showFailToast('请输入入库单号')
      return
    }
    if (!form.inboundDate) {
      showFailToast('请选择入库日期')
      return
    }
    const materialId = normalizeLongId(form.materialId)
    if (!materialId) {
      showFailToast('请输入有效物料 ID')
      return
    }
    if (!form.productName.trim()) {
      showFailToast('请输入成品名称')
      return
    }

    const confirmed = await confirmProjectAction({
      title: '确认成品入库',
      message: `本次将从 ${capacity.acceptanceNo} 入库 ${formatQty(qty)}。确认后将增加库存，请核对数量。`,
      confirmButtonText: '确认入库'
    })
    if (!confirmed) return

    const acceptanceRecordIdValue = acceptanceRecordId(capacity)
    if (!acceptanceRecordIdValue) {
      showFailToast('验收批次 ID 无效')
      return
    }
    let inboundId: string | null
    try {
      const customData = Object.keys(form.customData).length ? form.customData : undefined
      const inboundPayload = {
        inboundNo: form.inboundNo.trim(),
        projectId: currentProjectId,
        inboundDate: form.inboundDate,
        deliveryUnit: form.deliveryUnit.trim(),
        warehouseCode: 'default',
        warehouseName: '默认仓库',
        remark: form.remark.trim(),
        ...(customData ? { customData } : {}),
        items: [{
          acceptanceRecordId: acceptanceRecordIdValue,
          materialId,
          productName: form.productName.trim(),
          specModel: form.specModel.trim(),
          unit: form.unit.trim(),
          qty
        }]
      }
      inboundId = normalizeLongId(await createProductInbound(inboundPayload))
      if (!inboundId) throw new Error('入库单 ID 无效')
    } catch (reason) {
      submitError.value = errorMessage(reason)
      return
    }
    try {
      await confirmProductInbound(inboundId)
    } catch (reason) {
      pendingConfirmInboundId.value = inboundId
      submitError.value = errorMessage(reason)
      return
    }
    confirmedInboundId.value = inboundId
    showSuccessToast('成品已确认入库')
  } finally {
    submitting.value = false
  }
}

const confirmPendingInbound = async () => {
  if (submitting.value || confirmedInboundId.value || !pendingConfirmInboundId.value) return
  submitting.value = true
  submitError.value = ''
  try {
    await confirmProductInbound(pendingConfirmInboundId.value)
    confirmedInboundId.value = pendingConfirmInboundId.value
    pendingConfirmInboundId.value = null
    showSuccessToast('成品已确认入库')
  } catch (reason) {
    submitError.value = errorMessage(reason)
  } finally {
    submitting.value = false
  }
}

const retrySubmit = () => {
  if (pendingConfirmInboundId.value) void confirmPendingInbound()
  else if (!submitting.value) void submit()
}

const formatQty = (value: string | undefined) => formatDisplayNumber(value, '0')
const displayDate = (value: unknown) => formatDisplayDate(value, value == null || value === '' ? '-' : '日期异常')

onMounted(loadCapacities)
</script>

<style scoped>
.acceptance-inbound-page {
  padding-right: 12px;
  padding-bottom: calc(108px + env(safe-area-inset-bottom));
  padding-left: 12px;
  overflow-x: hidden;
  background:
    radial-gradient(circle at 100% 8%, rgb(40 120 232 / 8%), transparent 28%),
    linear-gradient(180deg, #f8fbff 0%, var(--ui-canvas) 32%, #eef3f9 100%);
}

.inbound-nav :deep(.van-nav-bar__title) {
  font-weight: 700;
  letter-spacing: .02em;
}

.inbound-hero {
  position: relative;
  overflow: hidden;
  padding: 20px 18px 24px;
  border: 1px solid rgb(40 120 232 / 15%);
  border-radius: var(--ui-radius-lg);
  background:
    radial-gradient(circle at 92% 14%, rgb(52 136 244 / 13%), transparent 30%),
    linear-gradient(145deg, #fff 0%, #f7faff 100%);
  box-shadow: var(--ui-shadow-card);
}

.inbound-hero__heading,
.capacity-heading,
.form-card__header,
.section-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.inbound-hero .eyebrow {
  margin-bottom: 10px;
  color: var(--ui-blue-600);
  letter-spacing: .08em;
}

.inbound-hero .headline {
  max-width: 88%;
  color: var(--ui-navy-950);
  font-size: clamp(23px, 6.8vw, 29px);
  line-height: 1.2;
  overflow-wrap: anywhere;
}

.inbound-hero .supporting {
  max-width: 92%;
  margin-top: 12px;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.65;
}

.hero-status,
.section-count,
.form-step {
  display: inline-flex;
  flex: none;
  min-height: 28px;
  align-items: center;
  padding: 4px 10px;
  border-radius: 999px;
  background: rgb(40 120 232 / 10%);
  color: var(--ui-blue-600);
  font-size: 12px;
  font-weight: 700;
}

.hero-status[data-state="pending"] {
  background: var(--ui-gold-050);
  color: var(--ui-gold-700);
}

.project-reference {
  display: flex;
  flex-wrap: wrap;
  gap: 5px 8px;
  margin: 10px 0 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.project-reference strong {
  color: var(--ui-navy-800);
  font-family: var(--ui-font-number);
  font-variant-numeric: tabular-nums;
  overflow-wrap: anywhere;
}

.hero-trace {
  position: absolute;
  right: -14px;
  bottom: 13px;
  width: 122px;
  height: 38px;
  opacity: .54;
  transform: rotate(-8deg);
}

.hero-trace::before {
  position: absolute;
  top: 18px;
  right: 0;
  left: 0;
  height: 1px;
  background: linear-gradient(90deg, transparent, var(--ui-gold-400), var(--ui-gold-700));
  content: '';
}

.hero-trace span {
  position: absolute;
  top: 14px;
  width: 9px;
  height: 9px;
  border: 2px solid var(--ui-gold-400);
  border-radius: 50%;
  background: #fff;
}

.hero-trace span:nth-child(1) { left: 16px; }
.hero-trace span:nth-child(2) { left: 62px; top: 8px; }
.hero-trace span:nth-child(3) { right: 8px; }

.workflow-card {
  position: relative;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 4px;
  margin: 12px 0 0;
  padding: 14px 10px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: rgb(255 255 255 / 94%);
  box-shadow: 0 5px 18px rgb(14 42 82 / 5%);
  list-style: none;
}

.workflow-card::before {
  position: absolute;
  top: 29px;
  right: 17%;
  left: 17%;
  height: 1px;
  background: var(--ui-border);
  content: '';
}

.workflow-card li {
  position: relative;
  z-index: 1;
  display: grid;
  justify-items: center;
  gap: 7px;
  min-width: 0;
  color: var(--ui-text-secondary);
  text-align: center;
}

.workflow-index {
  display: inline-grid;
  width: 30px;
  height: 30px;
  place-items: center;
  border: 1px solid var(--ui-border);
  border-radius: 50%;
  background: #fff;
  color: var(--ui-text-secondary);
  font-family: var(--ui-font-number);
  font-size: 13px;
  font-weight: 700;
}

.workflow-card li.is-active .workflow-index {
  border-color: var(--ui-blue-600);
  background: var(--ui-blue-600);
  color: #fff;
  box-shadow: 0 5px 12px rgb(40 120 232 / 22%);
}

.workflow-card li.is-complete .workflow-index {
  border-color: var(--ui-gold-600);
  background: var(--ui-gold-050);
  color: var(--ui-gold-700);
}

.workflow-copy {
  display: grid;
  gap: 2px;
  min-width: 0;
}

.workflow-copy strong {
  color: var(--ui-text);
  font-size: 12px;
  line-height: 1.3;
}

.workflow-copy small {
  font-size: 10px;
  line-height: 1.3;
}

.workspace-section {
  margin-top: 22px;
}

.section-heading {
  align-items: center;
  margin: 0 2px 10px;
}

.section-heading h2,
.form-card__header h2 {
  margin: 2px 0 0;
  color: var(--ui-text);
  font-size: 18px;
  line-height: 1.35;
}

.section-kicker {
  margin: 0;
  color: var(--ui-gold-700);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: .08em;
}

.section-count,
.form-step {
  min-height: 26px;
  padding: 3px 9px;
  background: rgb(96 115 141 / 9%);
  color: var(--ui-text-secondary);
}

.page-loading {
  min-height: 172px;
  justify-content: center;
  padding: 42px 0;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: #fff;
  color: var(--ui-text-secondary);
  box-shadow: var(--ui-shadow-card);
}

.capacity-list {
  display: grid;
  gap: 10px;
}

.capacity-card {
  position: relative;
  width: 100%;
  min-height: 126px;
  padding: 15px;
  overflow: hidden;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  color: var(--ui-text);
  background: #fff;
  box-shadow: var(--ui-shadow-card);
  text-align: left;
  transition:
    border-color var(--ui-motion-fast) var(--ui-ease-out),
    box-shadow var(--ui-motion-fast) var(--ui-ease-out),
    transform var(--ui-motion-fast) var(--ui-ease-out);
}

.capacity-card:not(:disabled):active {
  transform: scale(.985);
}

.capacity-card.selected {
  border-color: var(--ui-blue-600);
  box-shadow: 0 0 0 2px rgb(40 120 232 / 8%), var(--ui-shadow-card);
}

.capacity-card:disabled {
  cursor: not-allowed;
  opacity: .66;
}

.capacity-title {
  display: grid;
  gap: 4px;
  min-width: 0;
}

.capacity-title strong {
  color: var(--ui-navy-900);
  font-size: 16px;
  line-height: 1.35;
  overflow-wrap: anywhere;
}

.capacity-title small {
  color: var(--ui-text-secondary);
  font-size: 11px;
}

.capacity-status {
  min-width: 58px;
  justify-content: center;
  border: 0;
}

.capacity-metrics {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  margin-top: 15px;
  border-top: 1px solid rgb(221 229 239 / 80%);
}

.capacity-metrics > span {
  display: grid;
  gap: 5px;
  min-width: 0;
  padding: 12px 9px 0;
  border-right: 1px solid rgb(221 229 239 / 78%);
}

.capacity-metrics > span:first-child { padding-left: 0; }
.capacity-metrics > span:last-child { padding-right: 0; border-right: 0; }

.capacity-metrics small {
  color: var(--ui-text-secondary);
  font-size: 11px;
  line-height: 1.35;
}

.capacity-metrics strong {
  color: var(--ui-navy-900);
  font-family: var(--ui-font-number);
  font-size: 16px;
  font-variant-numeric: tabular-nums;
  line-height: 1.25;
  overflow-wrap: anywhere;
}

.capacity-metrics .available-metric strong {
  color: var(--ui-blue-600);
}

.capacity-selection {
  position: absolute;
  right: 14px;
  bottom: 14px;
  width: 18px;
  height: 18px;
  border: 2px solid var(--ui-border);
  border-radius: 50%;
  background: #fff;
}

.capacity-card.selected .capacity-selection {
  border: 5px solid var(--ui-blue-600);
}

.inbound-form {
  display: grid;
  gap: 12px;
  margin-top: 22px;
}

.form-card {
  margin: 0;
  padding: 16px;
  border-color: var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: #fff;
}

.form-intro-card {
  border-color: rgb(40 120 232 / 18%);
  background: linear-gradient(145deg, #fff, #f6f9ff);
}

.selected-source {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 5px 12px;
  margin-top: 14px;
  padding: 13px;
  border: 1px solid rgb(40 120 232 / 16%);
  border-radius: var(--ui-radius-sm);
  background: rgb(40 120 232 / 5%);
}

.selected-source__label {
  grid-column: 1 / -1;
  color: var(--ui-text-secondary);
  font-size: 11px;
}

.selected-source strong {
  min-width: 0;
  color: var(--ui-navy-900);
  font-size: 14px;
  overflow-wrap: anywhere;
}

.selected-source > span:last-child {
  color: var(--ui-text-secondary);
  font-size: 12px;
  text-align: right;
}

.selected-source b {
  color: var(--ui-blue-600);
  font-family: var(--ui-font-number);
}

.field-section {
  min-width: 0;
  border-style: solid;
}

.field-section:disabled {
  background: #f7f9fc;
}

.field-section legend {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 8px 0 0;
  color: var(--ui-navy-900);
  font-size: 15px;
  font-weight: 700;
}

.field-section legend span {
  color: var(--ui-gold-700);
  font-family: var(--ui-font-number);
  font-size: 11px;
}

.field-section :deep(.van-cell) {
  min-height: 58px;
  padding: 13px 0;
  border-bottom: 1px solid rgb(221 229 239 / 80%);
}

.field-section :deep(.van-cell:last-child) {
  border-bottom: 0;
}

.field-section :deep(.van-field__label) {
  width: 84px;
  color: var(--ui-text-secondary);
  font-size: 13px;
  font-weight: 600;
}

.field-section :deep(.van-field__control) {
  min-height: 32px;
  color: var(--ui-text);
  font-size: 14px;
}

.field-section :deep(textarea.van-field__control) {
  min-height: 76px;
  line-height: 1.55;
}

.consequence-note {
  display: grid;
  grid-template-columns: 24px minmax(0, 1fr);
  gap: 9px;
  align-items: start;
  margin: 0;
  padding: 13px 14px;
  border: 1px solid rgb(229 150 34 / 24%);
  border-radius: var(--ui-radius-sm);
  color: #9d5f08;
  background: var(--ui-gold-050);
  font-size: 12px;
  line-height: 1.6;
}

.consequence-note > span,
.state-symbol {
  display: inline-grid;
  width: 24px;
  height: 24px;
  place-items: center;
  border-radius: 50%;
  color: #fff;
  background: var(--ui-warning);
  font-family: var(--ui-font-number);
  font-weight: 800;
}

.state-card {
  display: grid;
  grid-template-columns: 32px minmax(0, 1fr);
  gap: 10px 8px;
  align-items: start;
  padding: 16px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: #fff;
  box-shadow: var(--ui-shadow-card);
}

.state-copy {
  display: grid;
  gap: 5px;
  min-width: 0;
}

.state-copy strong {
  color: var(--ui-text);
  font-size: 15px;
  line-height: 1.4;
  overflow-wrap: anywhere;
}

.state-card p {
  margin: 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.55;
  overflow-wrap: anywhere;
}

.failure-card {
  border-color: rgb(227 73 73 / 24%);
  background: linear-gradient(145deg, #fff, #fff8f8);
}

.failure-card .state-symbol {
  background: var(--ui-danger);
}

.state-action {
  grid-column: 1 / -1;
  width: 100%;
  min-height: 48px;
  border: 1px solid rgb(40 120 232 / 28%);
  border-radius: var(--ui-radius-sm);
}

.empty-state {
  min-height: 150px;
  align-content: center;
  text-align: left;
}

.empty-mark {
  position: relative;
  width: 30px;
  height: 30px;
  border: 2px solid var(--ui-border);
  border-radius: 8px;
  background: var(--ui-canvas);
}

.empty-mark::before,
.empty-mark::after {
  position: absolute;
  top: 8px;
  right: 6px;
  left: 6px;
  height: 2px;
  background: var(--ui-text-disabled);
  content: '';
}

.empty-mark::after { top: 16px; }

.submit-error {
  box-shadow: none;
}

.error-kicker {
  color: var(--ui-danger);
  font-size: 11px;
  font-weight: 700;
}

.inbound-action-bar {
  position: sticky;
  z-index: 8;
  bottom: calc(8px + env(safe-area-inset-bottom));
  display: grid;
  grid-template-columns: minmax(0, .8fr) minmax(160px, 1.2fr);
  gap: 12px;
  align-items: center;
  padding: 12px;
  border: 1px solid rgb(221 229 239 / 90%);
  border-radius: var(--ui-radius-md);
  background: rgb(255 255 255 / 96%);
  box-shadow: var(--ui-shadow-float);
  backdrop-filter: blur(14px);
}

.action-summary {
  display: grid;
  gap: 3px;
  min-width: 0;
}

.action-summary span {
  color: var(--ui-text-secondary);
  font-size: 10px;
}

.action-summary strong {
  color: var(--ui-navy-900);
  font-size: 12px;
  line-height: 1.4;
}

.submit-button,
.touch-target {
  min-height: 48px;
}

.submit-button {
  margin: 0;
  border-radius: var(--ui-radius-sm);
}

@media (max-width: 374px) {
  .acceptance-inbound-page {
    padding-right: 10px;
    padding-left: 10px;
  }

  .inbound-hero {
    padding: 18px 15px 22px;
  }

  .workflow-card {
    padding-right: 4px;
    padding-left: 4px;
  }

  .workflow-copy strong { font-size: 11px; }
  .workflow-copy small { font-size: 9px; }

  .capacity-card,
  .form-card {
    padding-right: 13px;
    padding-left: 13px;
  }

  .capacity-metrics > span {
    padding-right: 6px;
    padding-left: 6px;
  }

  .capacity-metrics strong { font-size: 14px; }

  .field-section :deep(.van-field__label) {
    width: 76px;
  }

  .inbound-action-bar {
    grid-template-columns: 1fr;
    gap: 8px;
  }

  .action-summary {
    grid-template-columns: auto 1fr;
    align-items: baseline;
    gap: 8px;
  }
}

@media (min-width: 410px) {
  .acceptance-inbound-page {
    padding-right: 18px;
    padding-left: 18px;
  }

  .inbound-hero {
    padding-right: 22px;
    padding-left: 22px;
  }

  .capacity-card,
  .form-card {
    padding-right: 18px;
    padding-left: 18px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .capacity-card,
  .submit-button,
  .state-action {
    transition: none;
  }

  .capacity-card:not(:disabled):active {
    transform: none;
  }
}
</style>
