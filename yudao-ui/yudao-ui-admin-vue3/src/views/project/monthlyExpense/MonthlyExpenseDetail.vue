<template>
  <Dialog v-model="visible" title="月度费用详情" width="min(1180px, calc(100vw - 32px))">
    <div class="monthly-expense-detail" v-loading="loading">
      <div v-if="error" class="monthly-expense-error" role="alert"><span>{{ error }}</span><el-button data-test="monthly-expense-detail-retry" @click="refresh">重新加载</el-button></div>
      <template v-if="(detail || group) && !error">
        <section v-if="detail" data-test="monthly-expense-record" class="monthly-expense-intro">
          <span class="monthly-expense-eyebrow">本笔录入记录</span>
          <h3>{{ detail.record.expenseMonth }} · {{ monthlyExpenseTypeLabel(detail.record.expenseType) }}</h3>
          <dl class="monthly-expense-info-grid">
            <div><dt>含税金额（元）</dt><dd>{{ formatTaxMoney(detail.record.totalAmount) }}</dd></div>
            <div><dt>税率</dt><dd>{{ detail.record.taxRate == null ? '—' : `${formatTaxMoney(detail.record.taxRate)}%` }}</dd></div>
            <div><dt>税后金额（元）</dt><dd>{{ formatTaxMoney(detail.record.netTotalAmount) }}</dd></div>
            <div><dt>本笔有效金额（元）</dt><dd>{{ snapshotAmount(detail.record) }}</dd></div>
            <div><dt>确认状态</dt><dd>{{ monthlyExpenseStatusLabel(detail.record.status) }}</dd></div>
            <div><dt>录入人</dt><dd>{{ detail.record.creatorName || '未提供' }}</dd></div>
            <div><dt>录入时间</dt><dd>{{ formatDisplayDateTime(detail.record.createTime) }}</dd></div>
            <div><dt>确认人</dt><dd>{{ detail.record.status === 'confirmed' ? detail.record.confirmUserName || '未提供' : '—' }}</dd></div>
            <div><dt>确认时间</dt><dd>{{ detail.record.confirmTime ? formatDisplayDateTime(detail.record.confirmTime) : '—' }}</dd></div>
          </dl>
          <p v-if="detail.record.status === 'pending'">请先核对下方分摊预览，再确认费用。预览尚未入账；当前有效分摊单独展示。</p>
        </section>
        <section v-else-if="group" data-test="monthly-expense-group" class="monthly-expense-intro"><span class="monthly-expense-eyebrow">公司成本来源 · 月度费用分组</span><h3>{{ group.expenseMonth }} · {{ monthlyExpenseTypeLabel(group.expenseType) }}</h3><p>展示该月同类型费用的当前有效分摊及历史，仅供查看。</p></section>
        <MonthlyExpensePreview v-if="detail?.preview && tab === 'current'" :preview="detail.preview" />
        <div class="monthly-expense-detail-tabs">
          <el-button data-test="monthly-expense-current" :type="tab === 'current' ? 'primary' : 'default'" @click="tab = 'current'">当前分摊</el-button>
          <el-button data-test="monthly-expense-history" :type="tab === 'history' ? 'primary' : 'default'" @click="showHistory">操作历史</el-button>
          <el-button data-test="monthly-expense-detail-refresh" :disabled="loading" plain @click="refresh"><Icon icon="ep:refresh" class="mr-5px" />刷新详情</el-button>
        </div>
        <section v-if="tab === 'history'" class="monthly-expense-history">
          <p class="monthly-expense-note">展示该月同类型费用的操作历史。历史快照仅供追溯，当前成本以“当前分摊”为准。</p>
          <div v-if="historyError" class="monthly-expense-error" role="alert"><span>{{ historyError }}</span><el-button data-test="monthly-expense-history-retry" @click="loadHistory">重新加载历史</el-button></div>
          <template v-else>
            <el-table v-loading="historyLoading" :data="history" row-key="id" class="monthly-expense-table" empty-text="暂无操作历史">
              <el-table-column label="操作" min-width="150" show-overflow-tooltip><template #default="{ row }">{{ historyActionLabel(row.actionType) }}</template></el-table-column>
              <el-table-column label="操作人" min-width="110" show-overflow-tooltip><template #default="{ row }">{{ row.operatorName || '未提供' }}</template></el-table-column>
              <el-table-column label="操作时间" min-width="175" show-overflow-tooltip><template #default="{ row }">{{ formatDisplayDateTime(row.operateTime) }}</template></el-table-column>
              <el-table-column label="操作前有效金额（元）" min-width="175" align="right" show-overflow-tooltip><template #default="{ row }">{{ snapshotAmount(row.beforeSnapshot.record) }}</template></el-table-column>
              <el-table-column label="操作后有效金额（元）" min-width="175" align="right" show-overflow-tooltip><template #default="{ row }">{{ snapshotAmount(row.afterSnapshot.record) }}</template></el-table-column>
              <el-table-column label="说明" prop="reason" min-width="180" show-overflow-tooltip />
              <el-table-column label="查看" width="100"><template #default="{ row }"><el-button data-test="monthly-expense-history-select" link type="primary" @click="selected = row">查看变更</el-button></template></el-table-column>
            </el-table>
            <div class="monthly-expense-pagination"><Pagination data-test="monthly-expense-history-pagination" v-model:page="historyPage" v-model:limit="historySize" :total="historyTotal" @pagination="loadHistory" /></div>
          </template>
          <p v-if="selected && !historyError" class="monthly-expense-history-selection">{{ historyActionLabel(selected.actionType) }} · {{ selected.operatorName || '未提供' }} · {{ formatDisplayDateTime(selected.operateTime) }}</p>
        </section>
        <section v-for="panel in panels" :key="panel.key" :data-test="`monthly-expense-snapshot-${panel.key}`" class="monthly-expense-snapshot" :class="{ 'monthly-expense-snapshot-history': tab === 'history' }">
          <div class="monthly-expense-section-heading"><h3>{{ panel.title }}</h3><span v-if="panel.snapshot.monthly">分摊版本 {{ panel.snapshot.monthly.version }}</span></div>
          <template v-if="tab === 'history'">
            <dl v-if="panel.snapshot.record" class="monthly-expense-info-grid">
              <div><dt>含税金额（元）</dt><dd>{{ formatTaxMoney(panel.snapshot.record.totalAmount) }}</dd></div>
              <div><dt>税率</dt><dd>{{ panel.snapshot.record.taxRate == null ? '—' : `${formatTaxMoney(panel.snapshot.record.taxRate)}%` }}</dd></div>
              <div><dt>税后金额（元）</dt><dd>{{ formatTaxMoney(panel.snapshot.record.netTotalAmount) }}</dd></div>
              <div><dt>本笔有效金额（元）</dt><dd>{{ snapshotAmount(panel.snapshot.record) }}</dd></div>
              <div><dt>确认状态</dt><dd>{{ monthlyExpenseStatusLabel(panel.snapshot.record.status) }}</dd></div>
            </dl>
            <p v-else class="monthly-expense-note">该快照无单笔费用记录。</p>
          </template>
          <template v-if="panel.snapshot.monthly">
            <dl class="monthly-expense-allocation-summary">
              <div><dt>当月已确认总额</dt><dd data-field="confirmedTotalAmount">{{ formatTaxMoney(panel.snapshot.monthly.confirmedTotalAmount, 2, true) }} 元</dd></div>
              <div><dt>当月工费总基数</dt><dd data-field="totalBasis">{{ formatTaxMoney(panel.snapshot.monthly.totalBasis, 2, true) }} 元</dd></div>
              <div><dt>项目分摊合计</dt><dd data-field="projectAmount">{{ formatTaxMoney(panel.snapshot.monthly.projectAmount, 2, true) }} 元</dd></div>
              <div><dt>公司成本转入</dt><dd data-field="companyAmount">{{ formatTaxMoney(panel.snapshot.monthly.companyAmount, 2, true) }} 元</dd></div>
              <div><dt>分摊合计</dt><dd data-field="allocatedTotal">{{ formatTaxMoney(panel.snapshot.monthly.allocatedTotal, 2, true) }} 元</dd></div>
            </dl>
            <p v-if="!panel.snapshot.monthly.allocations.length" class="monthly-expense-destination">当月无符合条件项目，费用归入公司成本。</p>
            <template v-else>
              <p class="monthly-expense-note">按当月工费比例统一分摊。{{ panel.snapshot.monthly.tailProjectCode ? `尾差首选项目：${panel.snapshot.monthly.tailProjectCode}。` : '' }}实际尾差调整逐行列示，极小金额时可能由多个项目依次扣回。</p>
              <el-table :data="panel.snapshot.monthly.allocations" row-key="projectId" class="monthly-expense-table">
                <el-table-column label="项目编号" prop="projectCode" min-width="135" show-overflow-tooltip />
                <el-table-column label="项目名称" prop="projectName" min-width="180" show-overflow-tooltip />
                <el-table-column label="当月工费基数（元）" min-width="170" align="right" show-overflow-tooltip><template #default="{ row }">{{ formatTaxMoney(row.basis) }}</template></el-table-column>
                <el-table-column label="分摊比例" min-width="110" align="right"><template #default="{ row }">{{ formatDecimalDisplay(row.ratio, '—', 2) }}%</template></el-table-column>
                <el-table-column label="舍入前金额（元）" prop="unroundedAmount" min-width="180" align="right" show-overflow-tooltip />
                <el-table-column label="四舍五入金额（元）" min-width="180" align="right" show-overflow-tooltip><template #default="{ row }">{{ formatTaxMoney(row.roundedAmount) }}</template></el-table-column>
                <el-table-column label="实际尾差调整（元）" min-width="180" align="right" show-overflow-tooltip><template #default="{ row }">{{ formatTaxMoney(row.tailAdjustment) }}</template></el-table-column>
                <el-table-column label="最终分摊金额（元）" min-width="180" align="right" show-overflow-tooltip><template #default="{ row }">{{ formatTaxMoney(row.amount) }}</template></el-table-column>
              </el-table>
            </template>
          </template>
          <p v-else class="monthly-expense-empty-result">尚无已确认费用的有效分摊。</p>
        </section>
      </template>
    </div>
    <template #footer>
      <template v-if="detail && !error">
        <el-button v-if="checkPermi(['project:monthly-expense:update'])" @click="emit('edit', detail.record.id)">修改金额</el-button>
        <el-button v-if="detail.record.status === 'pending' && checkPermi(['project:monthly-expense:confirm'])" type="primary" @click="emit('confirm', detail.record.id)">确认费用</el-button>
      </template>
      <el-button data-test="monthly-expense-detail-close" @click="visible = false">关闭</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import MonthlyExpensePreview from './MonthlyExpensePreview.vue'
import { assertMonthlyPreview, MonthlyExpenseApi, monthlyExpenseEffectiveAmount, monthlyExpenseTypeLabel, monthlyExpenseStatusLabel, type MonthlyExpenseDetail, type MonthlyExpenseHistory, type MonthlyExpenseMonthly, type MonthlyExpenseRecord, type MonthlyExpenseSnapshot } from '@/api/project/monthlyExpense'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { checkPermi } from '@/utils/permission'
import { formatTaxMoney } from '@/views/project/shared/taxMoney'

const snapshotAmount = (record?: MonthlyExpenseRecord | null) =>
  formatTaxMoney(record ? monthlyExpenseEffectiveAmount(record) : null)

const emit = defineEmits<{ edit: [id: string]; confirm: [id: string] }>()
const visible = ref(false), loading = ref(false), error = ref(''), tab = ref<'current' | 'history'>('current')
const detail = ref<MonthlyExpenseDetail>(), history = ref<MonthlyExpenseHistory[]>([]), selected = ref<MonthlyExpenseHistory>()
const group = ref<MonthlyExpenseMonthly>()
const historyLoading = ref(false), historyError = ref(''), historyPage = ref(1), historySize = ref(10), historyTotal = ref(0)
let recordId = '', requestedGroupId = '', generation = 0, historyGeneration = 0, disposed = false, historyLoaded = false
const allowed = () => checkPermi(['project:monthly-expense:query'])
const historyActionLabel = (action: string) => ({ monthly_expense_create: '新增月度费用', monthly_expense_update: '修改月度费用', monthly_expense_confirm: '确认月度费用', monthly_expense_recalculate: '重算月度费用' })[action] || '未知操作'
const panels = computed(() => {
  if ((!detail.value && !group.value) || error.value) return []
  if (tab.value === 'current') return [{ key: 'current', title: '当月有效分摊', snapshot: { monthly: group.value || detail.value?.monthly } as MonthlyExpenseSnapshot }]
  if (!selected.value || historyError.value || historyLoading.value) return []
  return [{ key: 'before', title: '操作前快照', snapshot: selected.value.beforeSnapshot }, { key: 'after', title: '操作后快照', snapshot: selected.value.afterSnapshot }]
})
const validId = (value: unknown) => (typeof value === 'string' || typeof value === 'number' && Number.isSafeInteger(value)) && /^[1-9]\d{0,18}$/.test(String(value)) && (String(value).length < 19 || String(value) <= '9223372036854775807')
const checkRecord = (value: MonthlyExpenseRecord) => {
  if (!value || !validId(value.id) || !validId(value.groupId) || typeof value.totalAmount !== 'string' || !value.totalAmount) throw new Error('月费记录不完整')
}
const checkMonthly = (value: MonthlyExpenseMonthly | null | undefined, groupId: string) => {
  if (value == null) return
  if (String(value.groupId) !== groupId || !Array.isArray(value.allocations)
      || (['confirmedTotalAmount', 'totalBasis', 'projectAmount', 'companyAmount', 'allocatedTotal', 'version'] as const).some(key => typeof value[key] !== 'string' || !value[key])) throw new Error('月度结果不完整')
  if (value.allocations.some(row => (['projectCode', 'projectName', 'basis', 'ratio', 'unroundedAmount', 'roundedAmount', 'tailAdjustment', 'amount'] as const).some(key => typeof row[key] !== 'string' || !row[key]))) throw new Error('分摊明细不完整')
}
const loadHistory = async () => {
  if (!visible.value || (!detail.value && !group.value) || disposed) return
  const current = ++historyGeneration, detailSequence = generation, groupId = String(group.value?.groupId || detail.value?.record.groupId)
  historyLoading.value = true; historyError.value = ''; history.value = []; selected.value = undefined
  if (!allowed()) { historyLoading.value = false; historyError.value = '月度费用历史查询失败：没有查看权限'; return }
  try {
    const result = await MonthlyExpenseApi.historyPage({ groupId, pageNo: historyPage.value, pageSize: historySize.value })
    if (disposed || current !== historyGeneration || detailSequence !== generation || !visible.value) return
    if (!allowed()) throw new Error('没有查看权限')
    if (!Array.isArray(result.list) || !Number.isSafeInteger(result.total) || result.total < 0) throw new Error('历史分页数据无效')
    for (const item of result.list) for (const snapshot of [item.beforeSnapshot, item.afterSnapshot]) {
      if (!snapshot || typeof snapshot !== 'object') throw new Error('历史快照缺失')
      if (snapshot.record) { checkRecord(snapshot.record); if (String(snapshot.record.groupId) !== groupId) throw new Error('历史归属不一致') }
      checkMonthly(snapshot.monthly, groupId)
    }
    history.value = result.list; historyTotal.value = result.total; historyLoaded = true
  } catch { if (!disposed && current === historyGeneration && detailSequence === generation) historyError.value = '月度费用历史查询失败：请核对权限、返回数据或网络后重新加载' }
  finally { if (!disposed && current === historyGeneration && detailSequence === generation) historyLoading.value = false }
}
const showHistory = () => { tab.value = 'history'; if (!historyLoaded && !historyLoading.value) void loadHistory() }
const refresh = async () => {
  if (!visible.value || (!recordId && !requestedGroupId) || disposed) return
  const current = ++generation, id = recordId, groupId = requestedGroupId
  historyGeneration++; historyLoaded = false; historyLoading.value = false; historyError.value = ''; history.value = []; selected.value = undefined; historyTotal.value = 0; historyPage.value = 1
  detail.value = undefined; group.value = undefined; error.value = ''; loading.value = true
  if (!allowed()) { loading.value = false; error.value = '月度费用详情查询失败：没有查看权限'; return }
  try {
    if (groupId) {
      const result = await MonthlyExpenseApi.getGroup(groupId)
      if (disposed || current !== generation || !visible.value) return
      if (!allowed()) throw new Error('没有查看权限')
      if (!result || !/^\d{4}-(0[1-9]|1[0-2])$/.test(result.expenseMonth) || !['manufacturing', 'social_insurance'].includes(result.expenseType)) throw new Error('月度分组结果缺失或无效')
      checkMonthly(result, groupId); group.value = result
    } else {
      const result = await MonthlyExpenseApi.get(id)
      if (disposed || current !== generation || !visible.value) return
      if (!allowed()) throw new Error('没有查看权限')
      checkRecord(result.record)
      if (String(result.record.id) !== id || !Object.prototype.hasOwnProperty.call(result, 'monthly')) throw new Error('费用归属不一致')
      if (result.record.status === 'pending') assertMonthlyPreview(result.preview, result.record)
      checkMonthly(result.monthly, String(result.record.groupId)); detail.value = result
    }
    if (tab.value === 'history') await loadHistory()
  } catch { if (!disposed && current === generation) error.value = '月度费用详情查询失败：请核对权限、返回数据或网络后重新加载' }
  finally { if (!disposed && current === generation) loading.value = false }
}
const open = async (id: string | number) => {
  if (disposed) return
  generation++; historyGeneration++; requestedGroupId = ''; group.value = undefined; visible.value = true; tab.value = 'current'; detail.value = undefined; error.value = ''; loading.value = false
  if (!validId(id)) { recordId = ''; error.value = '月度费用详情查询失败：记录标识无效，请重新加载列表'; return }
  recordId = String(id); await refresh()
}
const openGroup = async (groupId: string | number) => {
  if (disposed) return
  generation++; historyGeneration++; recordId = ''; requestedGroupId = ''; visible.value = true; tab.value = 'current'; detail.value = undefined; group.value = undefined; error.value = ''; loading.value = false
  if (!validId(groupId)) { error.value = '月度费用来源查询失败：分组标识无效，请重新加载列表'; return }
  requestedGroupId = String(groupId); await refresh()
}
watch(visible, value => { if (!value) { generation++; historyGeneration++; loading.value = false; historyLoading.value = false } }, { flush: 'sync' })
onBeforeUnmount(() => { disposed = true; generation++; historyGeneration++ })
defineExpose({ open, openGroup, refresh })
</script>
<style scoped lang="scss">@use './monthlyExpense.scss';</style>
