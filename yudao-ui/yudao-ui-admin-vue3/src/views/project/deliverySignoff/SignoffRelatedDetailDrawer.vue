<template>
  <el-drawer v-model="visible" :title="title" size="min(920px, 100%)" direction="rtl" append-to-body destroy-on-close @close="invalidateRequest">
    <section v-if="loading" role="status">正在加载{{ title }}…</section>
    <section v-else-if="errorMessage" class="related-detail__error" role="alert">
      <el-alert :title="errorMessage" type="error" :closable="false" show-icon />
      <el-button v-if="errorMessage !== unavailableMessage" plain type="primary" @click="loadDetail">重新加载</el-button>
    </section>
    <div v-else-if="project" class="related-detail">
      <el-descriptions title="项目基础信息" :column="2" border>
        <el-descriptions-item label="项目名称">{{ project.projectName }}</el-descriptions-item>
        <el-descriptions-item label="项目编号">{{ project.projectCode }}</el-descriptions-item>
        <el-descriptions-item label="项目类型">{{ getProjectTypeLabel(project.projectType) }}</el-descriptions-item>
        <el-descriptions-item label="项目状态">{{ getProjectStatusLabel(project.status) }}</el-descriptions-item>
        <el-descriptions-item label="客户名称">{{ project.customerName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="负责人">{{ formatBusinessName(project.ownerUserName, project.ownerUserId) }}</el-descriptions-item>
        <el-descriptions-item label="所属部门">{{ formatBusinessName(project.ownerDeptName, project.ownerDeptId) }}</el-descriptions-item>
        <el-descriptions-item label="产品名称">{{ project.productName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="规格型号">{{ project.specModel || '—' }}</el-descriptions-item>
        <el-descriptions-item label="产品数量">{{ formatQuantityDisplay(project.productQty, '—') }} {{ project.productUnit || '' }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ displayTime(project.createTime) }}</el-descriptions-item>
      </el-descriptions>
      <el-descriptions title="经营与计划" :column="2" border>
        <el-descriptions-item label="项目金额">{{ formatTaxMoney(project.effectiveContractAmount ?? project.netAmount ?? project.contractAmountText ?? project.contractAmount) }}</el-descriptions-item>
        <el-descriptions-item label="总成本">{{ formatTaxMoney(project.totalCostAmount, 2, true) }}</el-descriptions-item>
        <el-descriptions-item label="项目利润">{{ formatTaxMoney(project.profitAmount, 2, true) }}</el-descriptions-item>
        <el-descriptions-item label="毛利率">{{ formatTaxMoneyPercent(project.profitRate) }}</el-descriptions-item>
        <el-descriptions-item label="验收进度">{{ displayPercent(project.acceptanceProgressPercent) }}</el-descriptions-item>
        <el-descriptions-item label="开工日期">{{ displayDate(project.startDate) }}</el-descriptions-item>
        <el-descriptions-item label="回厂日期">{{ displayDate(project.returnToFactoryDate) }}</el-descriptions-item>
        <el-descriptions-item label="计划完工">{{ displayDate(project.planFinishDate) }}</el-descriptions-item>
        <el-descriptions-item label="实际完工">{{ displayDate(project.finishDate) }}</el-descriptions-item>
      </el-descriptions>
      <section><h3>备注</h3><p class="related-detail__remark">{{ project.remark || '暂无备注' }}</p></section>
    </div>
    <div v-else-if="outbound" class="related-detail">
      <el-descriptions title="出库基础信息" :column="2" border>
        <el-descriptions-item label="出库单号">{{ outbound.outboundNo }}</el-descriptions-item>
        <el-descriptions-item label="出库状态">{{ outboundStatusLabels[outbound.status] || '未知状态' }}</el-descriptions-item>
        <el-descriptions-item label="项目名称">{{ formatBusinessName(outbound.projectName, outbound.projectId) }}</el-descriptions-item>
        <el-descriptions-item label="客户名称">{{ outbound.customerName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="车辆号">{{ outbound.vehicleNo || '—' }}</el-descriptions-item>
        <el-descriptions-item label="出库日期">{{ displayDate(outbound.outboundDate) }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ displayTime(outbound.createTime) }}</el-descriptions-item>
        <el-descriptions-item label="出库总量">{{ formatQuantityDisplay(outbound.totalQty, '—') }}</el-descriptions-item>
      </el-descriptions>
      <section>
        <h3>出库明细</h3>
        <el-table :data="outbound.items || []" border size="small" empty-text="暂无出库明细">
          <el-table-column label="序号" type="index" width="56" />
          <el-table-column label="产品" prop="productName" min-width="130" show-overflow-tooltip />
          <el-table-column label="出库仓库" prop="warehouseName" min-width="110" show-overflow-tooltip />
          <el-table-column label="物料名称" prop="materialName" min-width="130" show-overflow-tooltip />
          <el-table-column label="规格" prop="specModel" min-width="100" show-overflow-tooltip />
          <el-table-column label="数量" align="right" min-width="90"><template #default="{ row }">{{ formatQuantityDisplay(row.qty, '—') }}</template></el-table-column>
          <el-table-column label="单位" prop="unit" min-width="60" />
          <el-table-column label="单价" align="right" min-width="85" show-overflow-tooltip><template #default="{ row }">{{ formatTaxMoney(row.netUnitPrice ?? row.unitPrice) }}</template></el-table-column>
          <el-table-column label="金额" align="right" min-width="90" show-overflow-tooltip><template #default="{ row }">{{ formatTaxMoney(row.netAmount ?? row.amount) }}</template></el-table-column>
          <el-table-column label="备注" prop="remark" min-width="120" show-overflow-tooltip />
        </el-table>
      </section>
      <el-descriptions title="确认信息" :column="2" border>
        <el-descriptions-item label="确认人">{{ formatBusinessName(outbound.confirmUserName, outbound.confirmUserId) }}</el-descriptions-item>
        <el-descriptions-item label="确认时间">{{ displayTime(outbound.confirmTime) }}</el-descriptions-item>
      </el-descriptions>
      <section><h3>备注</h3><p class="related-detail__remark">{{ outbound.remark || '暂无备注' }}</p></section>
    </div>
    <template #footer><el-button @click="visible = false">关闭</el-button></template>
  </el-drawer>
</template>

<script setup lang="ts">
import { ProjectBaseApi, type ProjectBaseVO } from '@/api/project/base'
import { ProjectProductOutboundApi, normalizePositiveLong, type ProjectProductOutboundVO } from '@/api/project/productOutbound'
import { getBusinessErrorMessage } from '@/config/axios/businessError.mjs'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatDecimalDisplay, formatQuantityDisplay } from '@/utils/numberDisplay'
import { formatTaxMoney, formatTaxMoneyPercent } from '../shared/taxMoney'
import { checkPermi } from '@/utils/permission'
import { formatBusinessName } from '@/views/project/shared/businessDisplay'
import { getProjectStatusLabel, getProjectTypeLabel } from '@/views/project/shared/projectDisplay'

type DetailKind = 'project' | 'outbound'
interface Selection { kind: DetailKind; id: string; projectId: string; signoffId?: string }

const props = defineProps<{ source?: { id?: string; projectId?: string; outboundId?: string }; active: boolean }>()
const visible = defineModel<boolean>({ default: false })
const selection = shallowRef<Selection>()
const project = ref<ProjectBaseVO>()
const outbound = ref<ProjectProductOutboundVO>()
const loading = ref(false)
const errorMessage = ref('')
const message = useMessage()
const canViewProject = computed(() => checkPermi(['project:base:query']))
const canViewOutbound = computed(() => checkPermi(['project:product-outbound:query']))
const currentProjectId = computed(() => normalizePositiveLong(props.source?.projectId))
const currentOutboundId = computed(() => normalizePositiveLong(props.source?.outboundId))
const currentSignoffId = computed(() => normalizePositiveLong(props.source?.id))
const title = computed(() => selection.value?.kind === 'outbound' ? '成品出库详情' : '项目档案详情')
const unavailableMessage = '记录不存在或无权限查看'
const unavailableCodes = new Set([403, 404, 1_050_100_000, 1_050_200_400])
const outboundStatusLabels: Record<ProjectProductOutboundVO['status'], string> = {
  draft: '草稿', confirmed: '已确认', reversed: '已冲销', delivered: '已送达', signed: '已签收'
}
let requestId = 0
const invalidateRequest = () => { requestId += 1 }

const displayDate = (value: unknown) => formatDisplayDate(value, value == null || value === '' ? '—' : '日期异常')
const displayTime = (value: unknown) => formatDisplayDateTime(value, value == null || value === '' ? '—' : '日期异常')
const displayPercent = (value: unknown) => value == null || value === '' ? '—' : `${formatDecimalDisplay(value, '—')}%`
const canView = (kind: DetailKind) => kind === 'project' ? canViewProject.value : canViewOutbound.value
const isAllowed = (target: Selection) => props.active && canView(target.kind)
  && target.signoffId === currentSignoffId.value && target.projectId === currentProjectId.value
  && (target.kind === 'project' || target.id === currentOutboundId.value)

const resetDetail = () => {
  invalidateRequest()
  selection.value = undefined
  project.value = undefined
  outbound.value = undefined
  errorMessage.value = ''
  loading.value = false
}

const loadDetail = async () => {
  const target = selection.value
  if (!target || !isAllowed(target)) return
  const id = ++requestId
  const isCurrent = () => id === requestId && visible.value && isAllowed(target)
  loading.value = true
  errorMessage.value = ''
  try {
    if (target.kind === 'project') {
      const data = await ProjectBaseApi.getProject(target.id, true)
      if (!isCurrent()) return
      if (normalizePositiveLong(data?.id) === target.id) project.value = data
      else errorMessage.value = unavailableMessage
    } else {
      const data = await ProjectProductOutboundApi.getOutbound(target.id, true)
      if (!isCurrent()) return
      if (normalizePositiveLong(data?.id) === target.id && normalizePositiveLong(data?.projectId) === target.projectId) outbound.value = data
      else errorMessage.value = unavailableMessage
    }
  } catch (error) {
    if (!isCurrent()) return
    const failure = error as { code?: string | number; response?: { status?: number } } | undefined
    errorMessage.value = unavailableCodes.has(Number(failure?.code)) || unavailableCodes.has(Number(failure?.response?.status))
      ? unavailableMessage : getBusinessErrorMessage(error, `${title.value}加载`)
  } finally {
    if (isCurrent()) loading.value = false
  }
}

const open = (kind: DetailKind) => {
  if (!props.active || !props.source) return
  if (!canView(kind)) {
    message.warning(kind === 'project' ? '没有项目档案查看权限' : '没有成品出库查看权限')
    return
  }
  const projectId = currentProjectId.value
  const id = kind === 'project' ? projectId : currentOutboundId.value
  if (!id || !projectId) {
    message.warning(unavailableMessage)
    return
  }
  resetDetail()
  selection.value = { kind, id, projectId, signoffId: currentSignoffId.value }
  visible.value = true
  void loadDetail()
}

watch(visible, (opened) => { if (!opened) resetDetail() }, { flush: 'sync' })
watch([() => props.active, currentProjectId, currentOutboundId, currentSignoffId, canViewProject, canViewOutbound], () => {
  if (!selection.value || isAllowed(selection.value)) return
  visible.value = false
  resetDetail()
}, { flush: 'sync' })
onBeforeUnmount(resetDetail)

defineExpose({ open })
</script>

<style scoped>
.related-detail { display: grid; gap: 18px; }
.related-detail h3 { margin: 0 0 8px; color: var(--ui-text); font-size: 16px; }
.related-detail__remark { margin: 0; white-space: pre-wrap; overflow-wrap: anywhere; }
.related-detail__error { display: grid; justify-items: start; gap: 12px; }
</style>
