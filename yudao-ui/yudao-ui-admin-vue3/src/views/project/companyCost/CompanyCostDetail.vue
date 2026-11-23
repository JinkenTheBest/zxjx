<template>
  <Dialog v-model="visible" title="公司成本详情" width="min(760px, calc(100vw - 32px))">
    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" />
    <div v-loading="loading" class="company-cost-detail">
      <template v-if="record">
        <div class="company-cost-intro"><span class="company-cost-eyebrow">公司费用 · 已入账</span><h3 :title="companyCostTypeLabel(record)">{{ companyCostTypeLabel(record) }}</h3><p>独立计入公司成本，不计入项目或客户利润。</p></div>
        <el-descriptions :column="2" border>
          <el-descriptions-item label="记录编号">{{ record.id }}</el-descriptions-item>
          <el-descriptions-item label="费用日期">{{ formatDisplayDate(record.occurDate) }}</el-descriptions-item>
          <template v-if="record.sourceType === 'MANUAL'">
            <el-descriptions-item label="含税金额（元）"><span class="company-cost-text">{{ formatTaxMoney(record.amount) }}</span></el-descriptions-item>
            <el-descriptions-item label="税率">{{ record.taxRate == null ? '—' : `${formatTaxMoney(record.taxRate)}%` }}</el-descriptions-item>
            <el-descriptions-item label="税后金额（元）"><span class="company-cost-text">{{ formatTaxMoney(record.netAmount) }}</span></el-descriptions-item>
          </template>
          <el-descriptions-item label="有效入账金额（元）"><span class="company-cost-text">{{ formatTaxMoney(record.effectiveAmount ?? record.netAmount ?? record.amount) }}</span></el-descriptions-item>
          <el-descriptions-item label="来源">{{ companyCostSourceLabel(record.sourceType) }}</el-descriptions-item>
          <el-descriptions-item label="录入人">{{ record.operatorName || record.operatorUserId }}</el-descriptions-item>
          <el-descriptions-item label="录入时间">{{ formatDisplayDateTime(record.createTime) }}</el-descriptions-item>
          <el-descriptions-item v-if="record.sourceType !== 'MANUAL'" label="来源单据" :span="2"><el-button link type="primary" :disabled="!canOpenSource(record)" @click="followSource">{{ companyCostSourceReference(record) }}</el-button><span v-if="!canOpenSource(record)">（无来源查看权限）</span></el-descriptions-item>
          <el-descriptions-item label="用途" :span="2"><div class="company-cost-text">{{ record.purpose || '—' }}</div></el-descriptions-item>
          <el-descriptions-item label="备注" :span="2"><div class="company-cost-text">{{ record.remark || '—' }}</div></el-descriptions-item>
        </el-descriptions>
      </template>
    </div>
    <template #footer><el-button @click="visible = false">关闭</el-button></template>
  </Dialog>
  <MonthlyExpenseDetail ref="monthlyRef" />
</template>
<script setup lang="ts">
import { CompanyCostApi, companyCostSourceLabel, companyCostSourceReference, companyCostSourceTarget, companyCostSourcePermission, companyCostTypeLabel, type CompanyCostVO } from '@/api/project/companyCost'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { checkPermi } from '@/utils/permission'
import { formatTaxMoney } from '@/views/project/shared/taxMoney'
import MonthlyExpenseDetail from '../monthlyExpense/MonthlyExpenseDetail.vue'
const visible = ref(false), loading = ref(false), error = ref(''), record = ref<CompanyCostVO>()
const monthlyRef = ref<InstanceType<typeof MonthlyExpenseDetail>>()
const router = useRouter()
const canOpenSource = (value: CompanyCostVO) => { const permission = companyCostSourcePermission(value.sourceType); return !permission || checkPermi([permission]) }
const openSource = async (value: CompanyCostVO) => {
  const target = companyCostSourceTarget(value)
  if (!checkPermi(['project:company-cost:query']) || !checkPermi([target.permission])) throw new Error('公司成本来源打开失败：没有来源查看权限')
  if (target.kind === 'monthly') await monthlyRef.value?.openGroup(target.id)
  else {
    try { await router.push({ name: 'ProjectMaterialRequisition', query: { id: target.id } }) }
    catch { throw new Error('公司成本来源打开失败：领料页面暂时不可用，请重试') }
  }
}
const followSource = async () => { if (!record.value) return; error.value = ''; try { await openSource(record.value) } catch (cause) { error.value = cause instanceof Error ? cause.message : '公司成本来源打开失败：请重新加载后重试' } }
let generation = 0
const open = async (id: string | number) => {
  const current = ++generation
  visible.value = true; record.value = undefined; error.value = ''; loading.value = false
  if (!checkPermi(['project:company-cost:query'])) { error.value = '公司成本详情查询失败：没有查看权限'; return }
  loading.value = true
  try { const result = await CompanyCostApi.get(id); if (current !== generation) return; if (!checkPermi(['project:company-cost:query'])) throw new Error('没有查看权限'); record.value = result }
  catch { if (current === generation) error.value = '公司成本详情查询失败：记录不可访问或服务暂时不可用，请核对权限后重试' }
  finally { if (current === generation) loading.value = false }
}
watch(visible, value => { if (!value) { generation++; loading.value = false } }, { flush: 'sync' })
onBeforeUnmount(() => { generation++ })
defineExpose({ open, openSource })
</script>
<style scoped lang="scss">@use './companyCost.scss';</style>
