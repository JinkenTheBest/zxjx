<template>
  <div class="reversal-history">
    <section v-if="application" class="reversal-history__section">
      <h3>本次冲销申请</h3>
      <dl class="reversal-history__fields">
        <div><dt>原入库单</dt><dd class="reversal-history__single" :title="application.sourceNo">{{ application.sourceNo }}</dd></div>
        <div><dt>入库来源</dt><dd>{{ sourceLabel(application.sourceType) }}</dd></div>
        <div><dt>仓库</dt><dd>{{ formatBusinessName(application.warehouseName, application.warehouseId) }}</dd></div>
        <div><dt>审批状态</dt><dd>{{ statusLabel(application.approvalStatus) }}</dd></div>
        <div><dt>申请人</dt><dd>{{ formatBusinessName(application.applicantUserName, application.applicantUserId) }}</dd></div>
        <div><dt>申请时间</dt><dd>{{ displayTime(application.submitTime) }}</dd></div>
        <div class="reversal-history__wide"><dt>冲销原因</dt><dd class="reversal-history__reason">{{ application.reason }}</dd></div>
      </dl>
    </section>
    <section class="reversal-history__section">
      <h3>历次冲销申请</h3>
      <el-table :data="history" empty-text="暂无冲销申请" size="small">
        <el-table-column label="申请时间" min-width="170"><template #default="{ row }">{{ displayTime(row.submitTime) }}</template></el-table-column>
        <el-table-column label="申请人" min-width="100"><template #default="{ row }">{{ formatBusinessName(row.applicantUserName, row.applicantUserId) }}</template></el-table-column>
        <el-table-column label="冲销原因" min-width="210"><template #default="{ row }"><span class="reversal-history__reason">{{ row.reason }}</span></template></el-table-column>
        <el-table-column label="审批状态" width="100"><template #default="{ row }">{{ statusLabel(row.approvalStatus) }}</template></el-table-column>
        <el-table-column label="最终审核人" min-width="110"><template #default="{ row }">{{ formatBusinessName(row.decisionUserName, row.decisionUserId) }}</template></el-table-column>
        <el-table-column label="审批意见" min-width="180"><template #default="{ row }"><span class="reversal-history__reason">{{ row.decisionReason || '—' }}</span></template></el-table-column>
        <el-table-column label="审批时间" min-width="170"><template #default="{ row }">{{ displayTime(row.decisionTime) }}</template></el-table-column>
      </el-table>
    </section>
    <section v-if="historyTasks" class="reversal-history__section">
      <h3>本次流程节点</h3>
      <el-table :data="historyTasks" empty-text="暂无流程节点记录" size="small">
        <el-table-column label="节点名称" prop="name" min-width="150" show-overflow-tooltip />
        <el-table-column label="节点状态" width="100"><template #default="{ row }">{{ taskStatusLabel(row.status) }}</template></el-table-column>
        <el-table-column label="节点意见" min-width="210"><template #default="{ row }"><span class="reversal-history__reason">{{ row.reason || '—' }}</span></template></el-table-column>
        <el-table-column label="到达时间" min-width="170"><template #default="{ row }">{{ displayTime(row.createTime) }}</template></el-table-column>
        <el-table-column label="办理时间" min-width="170"><template #default="{ row }">{{ displayTime(row.endTime) }}</template></el-table-column>
      </el-table>
    </section>
  </div>
</template>

<script setup lang="ts">
import type { InboundReversalApplication } from '@/api/project/material/inboundReversal'
import type { ProjectApprovalBpmTaskVO } from '@/api/project/approval'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatBusinessName } from '@/views/project/shared/businessDisplay'

defineProps<{ application?: InboundReversalApplication; history: InboundReversalApplication[]; historyTasks?: ProjectApprovalBpmTaskVO[] }>()
const displayTime = (value: unknown) => formatDisplayDateTime(value, value == null || value === '' ? '—' : '时间异常')
const sourceLabel = (type: string) => ({ project_purchase_inbound: '采购入库', product_inbound: '验收入库' }[type] || '来源未知')
const statusLabel = (status: string) => ({ processing: '审批中', approved: '已通过', rejected: '已拒绝' }[status] || '状态未知')
const taskStatusLabels: Record<number, string> = { [-2]: '已跳过', [-1]: '未开始', [0]: '待审批', [1]: '审批中', [2]: '已通过', [3]: '未通过', [4]: '已取消', [5]: '已退回', [7]: '通过中' }
const taskStatusLabel = (status?: number) => status == null ? '状态未知' : taskStatusLabels[status] || '状态未知'
</script>

<style scoped>
.reversal-history { display: grid; min-width: 0; gap: 16px; color: var(--ui-text); }
.reversal-history__section { min-width: 0; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.reversal-history h3 { margin: 0 0 14px; color: var(--ui-navy-900); font-size: 15px; }
.reversal-history__fields { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px 20px; margin: 0; }
.reversal-history__fields > div { display: grid; grid-template-columns: 80px minmax(0, 1fr); min-width: 0; gap: 8px; font-size: 13px; }
.reversal-history__fields dt { color: var(--ui-text-secondary); }
.reversal-history__fields dd { min-width: 0; margin: 0; }
.reversal-history__single { overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
.reversal-history__reason { white-space: pre-wrap; overflow-wrap: anywhere; line-height: 1.6; }
.reversal-history__wide { grid-column: 1 / -1; }
@media (max-width: 760px) { .reversal-history__fields { grid-template-columns: minmax(0, 1fr); } }
</style>
