<template>
  <main class="receipt-page">
    <header class="receipt-header">
      <div><h1><Icon icon="ep:money" />回款管理</h1><p>登记项目回款，核实到账后计入回款统计。</p></div>
      <div class="receipt-actions">
        <el-button :disabled="loading" @click="getList"><Icon icon="ep:refresh" class="mr-5px" />刷新</el-button>
        <el-button v-hasPermi="['project:receipt-record:create']" type="primary" @click="dialogRef?.open('create')">
          <Icon icon="ep:plus" class="mr-5px" />登记回款
        </el-button>
      </div>
    </header>
    <ContentWrap>
      <h2 class="receipt-heading">筛选回款</h2>
      <el-form ref="queryFormRef" :model="query" :inline="true" label-width="80px">
        <el-form-item label="回款单号" prop="receiptNo"><el-input v-model="query.receiptNo" clearable placeholder="请输入回款单号" @keyup.enter="handleQuery" /></el-form-item>
        <el-form-item label="项目" prop="projectId"><ProjectSelect v-model="query.projectId" /></el-form-item>
        <el-form-item label="付款方" prop="payerName"><el-input v-model="query.payerName" clearable placeholder="请输入付款方" @keyup.enter="handleQuery" /></el-form-item>
        <el-form-item label="回款日期" prop="receiptDate"><el-date-picker v-model="query.receiptDate" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始日期" end-placeholder="结束日期" /></el-form-item>
        <el-form-item label="状态" prop="approvalStatus">
          <el-select v-model="query.approvalStatus" clearable placeholder="全部状态"><el-option label="草稿" value="draft" /><el-option label="已确认" value="approved" /></el-select>
        </el-form-item>
        <el-form-item><el-button type="primary" @click="handleQuery">搜索</el-button><el-button @click="resetQuery">重置</el-button></el-form-item>
      </el-form>
    </ContentWrap>
    <ContentWrap :aria-busy="loading">
      <div class="receipt-list-heading"><h2 class="receipt-heading">回款列表</h2><span>{{ listError ? '数据未加载' : `共 ${total} 笔` }}</span></div>
      <div v-if="listError" class="receipt-error" role="alert"><el-alert :title="listError" type="error" show-icon :closable="false" /><el-button :disabled="loading" @click="getList">重新加载</el-button></div>
      <el-alert v-if="actionError" class="mb-12px" :title="actionError" type="error" show-icon :closable="false" />
      <el-table v-loading="loading" :data="list" row-key="id">
        <el-table-column label="回款单号" prop="receiptNo" min-width="170" show-overflow-tooltip />
        <el-table-column label="项目" min-width="180" show-overflow-tooltip><template #default="{ row }">{{ row.projectName || '项目名称未返回' }}</template></el-table-column>
        <el-table-column label="回款金额（元）" min-width="180" align="right"><template #default="{ row }"><strong class="receipt-amount">{{ formatCostAmount(String(row.receiptAmount)) }}</strong></template></el-table-column>
        <el-table-column label="回款日期" prop="receiptDate" width="120"><template #default="{ row }">{{ formatDisplayDate(row.receiptDate) }}</template></el-table-column>
        <el-table-column label="付款方" prop="payerName" min-width="160" show-overflow-tooltip />
        <el-table-column label="状态" width="100" align="center"><template #default="{ row }"><el-tag :type="row.approvalStatus === 'approved' ? 'success' : 'info'">{{ receiptStatusLabel(row.approvalStatus) }}</el-tag></template></el-table-column>
        <el-table-column label="操作" width="260" :fixed="list.length ? 'right' : false" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click="dialogRef?.open('detail', row.id)">详情</el-button>
            <template v-if="row.approvalStatus === 'draft'">
              <el-button v-hasPermi="['project:receipt-record:update']" link type="primary" :disabled="actionLoading" @click="dialogRef?.open('update', row.id)">编辑</el-button>
              <el-button v-hasPermi="['project:receipt-record:update']" link type="primary" :disabled="actionLoading" @click="handleAction(row, 'confirm')">确认到账</el-button>
              <el-button v-hasPermi="['project:receipt-record:delete']" link type="danger" :disabled="actionLoading" @click="handleAction(row, 'delete')">删除</el-button>
            </template>
          </template>
        </el-table-column>
        <template #empty>{{ loading ? '正在加载回款记录' : listError ? '加载失败，请重新加载' : '当前条件下暂无回款记录' }}</template>
      </el-table>
      <Pagination v-model:page="query.pageNo" v-model:limit="query.pageSize" :total="total" @pagination="getList" />
    </ContentWrap>
    <ReceiptRecordDialog ref="dialogRef" @success="getList" />
  </main>
</template>

<script setup lang="ts">
import { ElMessageBox, type FormInstance } from 'element-plus'
import { ReceiptRecordApi, receiptStatusLabel, type ReceiptRecordPageReqVO, type ReceiptRecordVO } from '@/api/project/receiptRecord'
import { normalizePositiveLong } from '@/api/project/productOutbound'
import ProjectSelect from '@/components/ProjectSelect/index.vue'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'
import { formatCostAmount } from '@/views/project/costApply/costApplyActions.mjs'
import ReceiptRecordDialog from './ReceiptRecordDialog.vue'
import { formatDisplayDate } from '@/utils/dateDisplay'

defineOptions({ name: 'ProjectReceiptRecord' })
const message = useMessage()
const query = reactive<ReceiptRecordPageReqVO>({ pageNo: 1, pageSize: 10, receiptNo: '', projectId: undefined, receiptDate: [], payerName: '', approvalStatus: undefined })
const queryFormRef = ref<FormInstance>()
const dialogRef = ref<InstanceType<typeof ReceiptRecordDialog>>()
const list = ref<ReceiptRecordVO[]>([])
const total = ref(0)
const loading = ref(false)
const listError = ref('')
const actionError = ref('')
const actionLoading = ref(false)
const latestRequest = createLatestRequest()
let active = true
const getList = () => latestRequest({
  request: ReceiptRecordApi.getPage,
  args: [{ ...query, receiptDate: query.receiptDate?.length ? [...query.receiptDate] : undefined }],
  onStart: () => { loading.value = true; listError.value = ''; list.value = []; total.value = 0 },
  onSuccess: (page) => { if (active) { list.value = page.list; total.value = page.total } },
  onError: () => { if (active) listError.value = '回款列表加载失败，请重新加载。' },
  onFinish: () => { if (active) loading.value = false }
})
const handleQuery = () => { query.pageNo = 1; void getList() }
const resetQuery = () => { queryFormRef.value?.resetFields(); handleQuery() }

const handleAction = async (row: ReceiptRecordVO, action: 'confirm' | 'delete') => {
  if (actionLoading.value || row.approvalStatus !== 'draft') return
  actionLoading.value = true
  actionError.value = ''
  try {
    const id = normalizePositiveLong(row.id)
    if (!id) throw new Error('回款记录编号无效，请刷新列表。')
    let result: unknown
    if (action === 'confirm') {
      await ElMessageBox.confirm(`确认回款单「${row.receiptNo}」的 ${formatCostAmount(String(row.receiptAmount))} 元已实际到账？确认后将计入回款统计，不能再编辑或删除。`, '确认到账', { type: 'warning', confirmButtonText: '确认已到账', cancelButtonText: '暂不确认' })
      if (!active) return
      result = await ReceiptRecordApi.confirm(id)
    } else {
      const { value } = await ElMessageBox.prompt(`确认删除草稿「${row.receiptNo}」？请填写删除原因。`, '删除回款草稿', { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消', inputType: 'textarea', inputValidator: (value) => Boolean(value?.trim()) && value.trim().length <= 500 || '请填写删除原因（最多500字）' })
      if (!active) return
      result = await ReceiptRecordApi.delete(id, value.trim())
    }
    if (result !== true) throw new Error(action === 'confirm' ? '确认到账未成功，请刷新核实状态。' : '删除未成功，请刷新核实状态。')
    if (!active) return
    message.success(action === 'confirm' ? '已确认到账' : '回款草稿已删除')
    await getList()
  } catch (error) {
    if (active && error !== 'cancel' && error !== 'close') actionError.value = error instanceof Error ? error.message : '操作未完成，请刷新核实回款状态后重试。'
  } finally { actionLoading.value = false }
}
onMounted(getList)
onBeforeUnmount(() => { active = false })
</script>

<style scoped>
.receipt-page { display: grid; gap: 16px; color: #203754; }
.receipt-header { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 16px 20px; border: 1px solid #dce5ef; border-left: 4px solid #c7a55d; border-radius: 8px; background: #fff; }
.receipt-header h1 { display: flex; align-items: center; gap: 10px; margin: 0; font-size: 21px; }
.receipt-header p { margin: 6px 0 0; color: #66778e; font-size: 13px; }
.receipt-actions { display: flex; flex-shrink: 0; }
.receipt-heading { margin: 0 0 16px; font-size: 16px; }
.receipt-list-heading { display: flex; justify-content: space-between; gap: 16px; }
.receipt-list-heading > span { color: #66778e; font-size: 13px; }
.receipt-amount { color: #234e7a; font-variant-numeric: tabular-nums; }
.receipt-error { display: flex; gap: 12px; align-items: center; margin-bottom: 14px; }
@media (max-width: 700px) { .receipt-header { align-items: flex-start; flex-direction: column; } }
</style>
