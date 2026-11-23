<script setup lang="ts">
import BusinessDatePicker from '@/components/BusinessDatePicker.vue'
import { createLaborSubmission, laborTimingNote, validateLabor } from '@/domain/assignmentLabor'
import FloatingAction from '@/components/FloatingAction.vue'
import ProcessProgress from '@/components/ProcessProgress.vue'
import { computed, onMounted, ref, watch } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { authState } from '@/stores/auth'
import { navigateTo, replaceWith } from '@/platform/navigation'
import { normalizeLongId } from '@/domain/longId'

import { assignTask, generateTasks, getDepts, getProjectOptions, getTaskPage, getTemplateOptions, getUsers, withdrawTask, type ProcessTask, type SimpleOption } from '@/api/projectProcess'
import BusinessPager from '@/components/BusinessPager.vue'
import BusinessPicker, { type PickerOption } from '@/components/BusinessPicker.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import TaxAmountFields from '@/components/TaxAmountFields.vue'
import { formatDate, formatNumber, today, createRequestId } from '@/domain/businessDisplay'
import { effectiveAmount, formatTaxTotal, isSavedTaxRateLocked, savedTaxRate, taxRateError } from '@/domain/taxAmount'
import { decidePermission } from '@/platform/permissions'

type Mode = 'list' | 'generate' | 'assign'
type Action = 'assign' | 'withdraw'
const PAGE_SIZE = 10
const mode = ref<Mode>('list'), rows = ref<ProcessTask[]>([]), total = ref(0), pageNo = ref(1), keyword = ref(''), status = ref('')
const loading = ref(false), saving = ref(false), error = ref(''), formError = ref(''), target = ref<ProcessTask>()
const projects = ref<SimpleOption[]>([]), templates = ref<SimpleOption[]>([]), depts = ref<SimpleOption[]>([]), users = ref<SimpleOption[]>([])
const projectId = ref(''), generateProjectId = ref(''), templateId = ref(''), ownerDeptId = ref(''), ownerUserId = ref(''), reason = ref(''), action = ref<Action>('assign')
const additionalLaborAmount = ref(''), taxRate = ref('0'), feeDate = ref(today())
const laborSubmission = createLaborSubmission(() => createRequestId('process-labor'))
const allowed = computed(() => { authState.permissions; authState.token; return decidePermission('project:process-task:query') })
const can = (permission: string) => decidePermission(permission) === 'allowed'
const options = (items: SimpleOption[]): PickerOption[] => items.map((item) => ({ label: item.name, value: item.id }))
const projectOptions = computed(() => options(projects.value)), templateOptions = computed(() => options(templates.value)), deptOptions = computed(() => options(depts.value)), userOptions = computed(() => options(users.value))
const statusOptions: PickerOption[] = [{ label: '全部状态', value: '' }, { label: '待开工', value: 'pending' }, { label: '进行中', value: 'in_progress' }, { label: '已暂停', value: 'paused' }, { label: '待交接审核', value: 'pending_review' }, { label: '已完工', value: 'finished' }, { label: '返工', value: 'rework' }, { label: '已取消', value: 'canceled' }]
const statusLabel = (value: string) => statusOptions.find((item) => item.value === value)?.label || value
const actionLabel = computed(() => {
  if (action.value === 'withdraw') return '撤回派工'
  return target.value?.ownerUserId ? '改派' : '派工'
})
const loadOptions = async () => { if (!projects.value.length) [projects.value, templates.value, depts.value, users.value] = await Promise.all([getProjectOptions('PROCESS'), getTemplateOptions(), getDepts(), getUsers()]) }
const load = async () => { loading.value = true; error.value = ''; try { const result = await getTaskPage({ pageNo: pageNo.value, pageSize: PAGE_SIZE, processName: keyword.value.trim() || undefined, projectId: projectId.value || undefined, status: status.value || undefined }); rows.value = result.list; total.value = result.total } catch (cause) { error.value = cause instanceof Error ? cause.message : '工序任务列表读取：加载失败' } finally { loading.value = false } }
const openDetail = async (id: string) => { try { await navigateTo(`/pages/process-tasks/detail?id=${encodeURIComponent(id)}`) } catch { error.value = '工序详情页面打开失败，请重试' } }
const openGenerate = async () => { await loadOptions(); generateProjectId.value = ''; templateId.value = ''; formError.value = ''; mode.value = 'generate' }
const generate = async () => { if (saving.value || !generateProjectId.value || !templateId.value) { formError.value = '工序生成：请选择加工项目和工序模板'; return } saving.value = true; formError.value = ''; try { await generateTasks(generateProjectId.value, templateId.value); uni.showToast({ title: '工序已生成', icon: 'success' }); mode.value = 'list'; await load() } catch (cause) { formError.value = cause instanceof Error ? cause.message : '工序生成：操作失败' } finally { saving.value = false } }
const openAssignment = async (item: ProcessTask, selected: Action) => { if (item.projectType !== 'PROCESS') { uni.showToast({ title: '工序派工：维修项目不生成加工工序', icon: 'none' }); return } await loadOptions(); target.value = item; action.value = selected; additionalLaborAmount.value = ''; taxRate.value = '0'; feeDate.value = today(); laborSubmission.reset(); ownerDeptId.value = item.ownerDeptId || ''; ownerUserId.value = item.ownerUserId || ''; reason.value = ''; formError.value = ''; mode.value = 'assign' }
const submitAssignment = async () => {
  if (!target.value || saving.value) return
  if (action.value === 'withdraw' ? !reason.value.trim() : !ownerDeptId.value || !ownerUserId.value) { formError.value = action.value === 'withdraw' ? '工序撤回派工：请填写原因' : `工序${actionLabel.value}：请选择部门和负责人`; return }
  if (action.value !== 'withdraw') {
    const issue = validateLabor(additionalLaborAmount.value, feeDate.value, today()) || taxRateError(taxRate.value)
      || (!additionalLaborAmount.value.trim() && isSavedTaxRateLocked(taxRate.value) ? '填写税率时须填写本次追加工费' : '')
    if (issue) { formError.value = `工序${actionLabel.value}：${issue}`; return }
  }
  if (action.value === 'withdraw') { const confirmed = await new Promise<boolean>((resolve) => uni.showModal({ title: '撤回派工', content: '确认撤回当前工序的派工？', success: (result) => resolve(result.confirm), fail: () => resolve(false) })); if (!confirmed) return }
  saving.value = true; formError.value = ''
  try {
    if (action.value === 'withdraw') await withdrawTask(target.value.id, reason.value.trim())
    else {
      const owner = { id: target.value.id, ownerDeptId: ownerDeptId.value, ownerUserId: ownerUserId.value, reason: reason.value.trim() }
      const labor = laborSubmission.prepare({
        ...owner,
        action: action.value,
        additionalLaborAmount: additionalLaborAmount.value,
        taxRate: savedTaxRate(taxRate.value),
        feeDate: feeDate.value
      })
      await assignTask({ ...owner, ...labor })
    }
    uni.showToast({ title: '派工操作成功', icon: 'success' }); mode.value = 'list'; await load()
  }
  catch (cause) { formError.value = cause instanceof Error ? cause.message : `工序${actionLabel.value}：操作失败` }
  finally { saving.value = false }
}
const backToList = () => { mode.value = 'list' }
const sourceTaskId = ref('')
onLoad(query => { sourceTaskId.value = normalizeLongId(query?.id) || ''; if (sourceTaskId.value) void replaceWith(`/pages/process-tasks/detail?id=${sourceTaskId.value}`).catch(() => { error.value = '工序详情页面打开失败，请重试' }) })
watch(pageNo, () => void load())
onMounted(async () => { if (allowed.value === 'allowed') { if (sourceTaskId.value) return; try { await loadOptions() } catch (cause) { error.value = cause instanceof Error ? cause.message : '工序选项读取：加载失败' }; await load() } })
</script>

<template>
  <view class="business-page secondary-page"><PageHeader :title="mode==='list'?'管理工序':mode==='generate'?'从模板生成工序':actionLabel" eyebrow="PROCESS TASK" back :back-action="mode==='list' ? undefined : backToList" />
    <BusinessState v-if="allowed==='denied'" type="denied" title="无工序任务查看权限" />
    <template v-else-if="mode==='list'">
      <view class="business-toolbar zx-card"><input v-model="keyword" placeholder="工序名称" @confirm="pageNo=1;load()" /><button @click="pageNo=1;load()">查询</button></view><view class="filters"><BusinessPicker v-model="projectId" :options="[{label:'全部项目',value:''},...projectOptions]" @update:model-value="pageNo=1;load()" /><BusinessPicker v-model="status" :options="statusOptions" @update:model-value="pageNo=1;load()" /></view>
      
      <BusinessState v-if="loading" type="loading" title="正在读取工序任务" /><BusinessState v-else-if="error" type="error" title="工序任务加载失败" :description="error" @click="load" /><BusinessState v-else-if="!rows.length" type="empty" title="暂无工序任务" />
      <view v-if="rows.length" class="record-list"><view v-for="item in rows" :key="item.id" class="business-card zx-card"><view class="business-card__head"><view class="business-card__copy"><text class="business-card__title">{{ item.processName }}</text><text class="business-card__sub">{{ item.projectName || '项目名称暂缺' }} · {{ item.processCode }}</text></view><text class="business-status" :class="{'business-status--warn':item.overdue,'business-status--info':!item.overdue && item.status==='in_progress'}">{{ statusLabel(item.status) }}</text></view><ProcessProgress :value="item.progressPercent" /><view class="business-grid"><view><text>目标数量</text><text>{{ formatNumber(item.targetQty) }}</text></view><view><text>负责人</text><text>{{ item.ownerUserName || '未分配' }}</text></view><view><text>计划完成</text><text>{{ formatDate(item.planFinishDate) }}</text></view><view><text>初始工费</text><text>{{ formatNumber(effectiveAmount(item.initialLaborAmount, item.netInitialLaborAmount)) }}</text></view><view><text>累计追加工费</text><text>{{ formatTaxTotal(item.additionalLaborAmount) }}</text></view><view><text>工序总工费</text><text>{{ formatTaxTotal(item.totalLaborAmount) }}</text></view><view><text>逾期</text><text>{{ item.overdue ? `${item.overdueDays||0}天` : '否' }}</text></view></view><view class="business-actions"><button @click="openDetail(item.id)">详情</button><button v-if="can('project:process-task:update') && ['pending','in_progress','paused'].includes(item.status)" @click="openAssignment(item,'assign')">{{ item.ownerUserId ? '改派' : '派工' }}</button><button v-if="can('project:process-task:update') && item.status==='pending' && item.ownerDeptId && item.ownerUserId" class="danger" @click="openAssignment(item,'withdraw')">撤回派工</button></view></view>
      </view><BusinessPager v-model:page="pageNo" :page-size="PAGE_SIZE" :total="total" />
    </template>
    <template v-else-if="mode==='generate'"><view class="form-card zx-card"><text class="form-card__title">项目与工序模板</text><label class="form-field"><text>加工项目 *</text><BusinessPicker v-model="generateProjectId" :options="projectOptions" /></label><label class="form-field"><text>工序模板 *</text><BusinessPicker v-model="templateId" :options="templateOptions" /></label></view><text v-if="formError" class="form-error">{{ formError }}</text><button class="primary-submit" :disabled="saving" @click="generate">{{ saving?'生成中…':'生成工序' }}</button></template>
    <template v-else-if="mode==='assign' && target"><view class="business-card zx-card"><text class="business-card__title">{{ target.projectName }} · {{ target.processName }}</text></view><view class="form-card zx-card"><text class="form-card__title">{{ actionLabel }}</text><template v-if="action!=='withdraw'"><label class="form-field"><text>负责部门 *</text><BusinessPicker v-model="ownerDeptId" :options="deptOptions" /></label><label class="form-field"><text>负责人 *</text><BusinessPicker v-model="ownerUserId" :options="userOptions" /></label></template><template v-if="action!=='withdraw'">
        <TaxAmountFields v-model:amount="additionalLaborAmount" v-model:tax-rate="taxRate"
          amount-label="含税追加工费" net-label="税后追加工费" placeholder="选填" :amount-disabled="saving" :locked="saving" />
        <label v-if="additionalLaborAmount.trim()" class="form-field"><text>工费日期 *</text><BusinessDatePicker :value="feeDate" :start="today()" @change="feeDate=$event.detail.value" /></label></template><label class="form-field"><text>原因{{ action==='withdraw'?' *':'' }}</text><textarea v-model="reason" /></label><text class="section-note">{{ action==='withdraw' ? '撤回派工不新增工费。' : laborTimingNote(target.startTime) }}</text></view><text v-if="formError" class="form-error" :class="{ 'assignment-error': action !== 'withdraw' }">{{ formError }}</text><button class="primary-submit" :disabled="saving" @click="submitAssignment">{{ saving?'提交中…':`确认${actionLabel}` }}</button></template><view class="empty-gap" />
  <FloatingAction v-if="allowed!=='denied' && mode==='list' && can('project:process-task:create')" label="从模板生成工序" @click="openGenerate" />
  </view>
</template>

<style scoped>
.assignment-error{padding:0;background:none}
.filters{display:grid;grid-template-columns:1fr 1fr;gap:14rpx;margin:16rpx 0}</style>
