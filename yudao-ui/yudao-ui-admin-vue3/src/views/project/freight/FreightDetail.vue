<template>
  <Dialog v-model="visible" title="运费详情" width="min(980px, calc(100vw - 32px))">
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
    <div v-loading="loading" class="freight-detail">
      <template v-if="record">
        <div class="freight-intro"><span class="freight-eyebrow">运费记录 · 已提交</span><h3>运费单 {{ record.id }}</h3><p>该记录已直接计入项目成本，仅供查看。</p></div>
        <el-descriptions :column="2" border>
          <el-descriptions-item label="发生日期">{{ formatDisplayDate(record.occurDate) }}</el-descriptions-item>
          <el-descriptions-item label="运费方向">{{ record.direction === 'INBOUND' ? '回厂' : '出厂' }}</el-descriptions-item>
          <el-descriptions-item label="含税运费总额">{{ formatTaxMoney(record.totalAmount, 2, true) }} 元</el-descriptions-item>
          <el-descriptions-item label="有效运费总额">{{ formatTaxMoney(record.effectiveTotalAmount ?? record.totalAmount, 2, true) }} 元</el-descriptions-item>
          <el-descriptions-item label="录入人">{{ record.operatorName || record.operatorUserId }}</el-descriptions-item>
          <el-descriptions-item label="录入时间">{{ formatDisplayDateTime(record.createTime) }}</el-descriptions-item>
          <el-descriptions-item label="成本来源">运费分配</el-descriptions-item>
        </el-descriptions>
        <div class="freight-section-heading"><h3>项目承担明细</h3><span>{{ record.allocations.length }} 个项目</span></div>
        <el-table :data="record.allocations" class="freight-table">
          <el-table-column label="项目编号" prop="projectCode" min-width="145" show-overflow-tooltip />
          <el-table-column label="项目名称" prop="projectName" min-width="155" show-overflow-tooltip />
          <el-table-column label="含税承担额（元）" min-width="150" align="right" show-overflow-tooltip>
            <template #default="{ row }">{{ formatTaxMoney(row.allocatedAmount, 2, true) }}</template>
          </el-table-column>
          <el-table-column label="税率" min-width="110" align="right" show-overflow-tooltip>
            <template #default="{ row }">{{ row.taxRate == null ? '—' : `${formatTaxMoney(row.taxRate)}%` }}</template>
          </el-table-column>
          <el-table-column label="税后承担额（元）" min-width="155" align="right" show-overflow-tooltip>
            <template #default="{ row }">{{ formatTaxMoney(row.netAllocatedAmount) }}</template>
          </el-table-column>
          <el-table-column label="有效承担额（元）" min-width="170" align="right" show-overflow-tooltip>
            <template #default="{ row }">{{ formatTaxMoney(row.effectiveAllocatedAmount ?? row.netAllocatedAmount ?? row.allocatedAmount) }}</template>
          </el-table-column>
        </el-table>
        <div class="freight-section-heading"><h3>凭据附件</h3></div>
        <UploadFile :model-value="record.attachmentUrls" disabled />
      </template>
    </div>
    <template #footer><el-button @click="visible = false">关闭</el-button></template>
  </Dialog>
</template>
<script setup lang="ts">
import { FreightApi, type FreightVO } from '@/api/project/freight'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { checkPermi } from '@/utils/permission'
import { formatTaxMoney } from '@/views/project/shared/taxMoney'
const visible = ref(false), loading = ref(false), error = ref('')
const record = ref<FreightVO>()
let generation = 0
const open = async (id: string | number) => {
  const current = ++generation
  visible.value = true; record.value = undefined; error.value = ''; loading.value = false
  if (!checkPermi(['project:freight:query'])) { error.value = '运费详情查询失败：没有查看权限'; return }
  loading.value = true
  try { const result = await FreightApi.get(id); if (current === generation) record.value = result }
  catch { if (current === generation) error.value = '运费详情查询失败：单据不可访问或服务暂时不可用，请核对权限后重试' }
  finally { if (current === generation) loading.value = false }
}
watch(visible, value => { if (!value) { generation++; loading.value = false } })
defineExpose({ open })
</script>
<style scoped lang="scss">
@use './freight.scss';

.freight-detail :deep(.el-descriptions__content) { overflow-wrap: anywhere; }
</style>
