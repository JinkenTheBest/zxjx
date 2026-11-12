<template>
  <Dialog v-model="visible" title="新增运费" width="min(860px, calc(100vw - 32px))" :before-close="beforeClose" :close-on-press-escape="!saving && !uploading">
    <div class="freight-intro"><span class="freight-eyebrow">运费登记</span><h3>填写凭据与项目分配</h3><p>提交后直接计入各项目成本，无需审批，已提交记录不可修改。</p></div>
    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mb-16px" />
    <el-form :model="form" :disabled="saving" label-width="96px" class="freight-form">
      <div class="freight-form-grid">
        <el-form-item label="发生日期" required><el-date-picker v-model="form.occurDate" type="date" value-format="YYYY-MM-DD" placeholder="请选择发生日期" class="!w-full" /></el-form-item>
        <el-form-item label="运费方向" required><el-radio-group v-model="form.direction"><el-radio value="INBOUND">回厂</el-radio><el-radio value="OUTBOUND">出厂</el-radio></el-radio-group></el-form-item>
        <el-form-item label="运费总额" required><el-input v-model="form.totalAmount" inputmode="decimal" placeholder="请输入运费总额"><template #append>元</template></el-input></el-form-item>
      </div>
      <el-form-item label="凭据附件" required><UploadFile v-model="form.attachmentUrls" :disabled="saving" @uploading="uploading = $event" /></el-form-item>
      <div class="freight-section-heading"><h3>项目分配</h3><el-button :disabled="saving" plain type="primary" @click="form.allocations.push({ projectId: undefined, allocatedAmount: '' })"><Icon icon="ep:plus" class="mr-5px" />添加项目</el-button></div>
      <p class="freight-note">可选择已完成项目。逐项目填写承担金额，分配合计须等于总额。</p>
      <el-table :data="form.allocations" class="freight-table">
        <el-table-column label="项目" min-width="290"><template #default="{ row }"><ProjectSelect v-model="row.projectId" :disabled="saving" class="!w-full" /></template></el-table-column>
        <el-table-column label="分配金额（元）" min-width="180"><template #default="{ row }"><el-input v-model="row.allocatedAmount" :disabled="saving" inputmode="decimal" placeholder="请输入金额" /></template></el-table-column>
        <el-table-column label="操作" width="76"><template #default="{ $index }"><el-button :disabled="saving || form.allocations.length === 1" type="danger" link @click="form.allocations.splice($index, 1)">移除</el-button></template></el-table-column>
      </el-table>
      <div class="freight-allocation-total" aria-live="polite"><span>已分配 <strong>{{ allocated }}</strong> 元</span><span :class="{ 'freight-difference': remaining !== '0.00' }">未分配 <strong>{{ remaining }}</strong> 元</span></div>
    </el-form>
    <template #footer><el-button :disabled="saving || uploading" @click="visible = false">取消</el-button><el-button type="primary" :loading="saving" :disabled="uploading" @click="save">提交运费</el-button></template>
  </Dialog>
</template>
<script setup lang="ts">
import ProjectSelect from '@/components/ProjectSelect/index.vue'
import { checkPermi } from '@/utils/permission'
import { useFreightForm } from './useFreightForm'
const emit = defineEmits(['success'])
const message = useMessage()
const { visible, saving, uploading, error, form, allocated, remaining, open, save } = useFreightForm(
  () => checkPermi(['project:freight:create']),
  () => { message.success('运费提交成功'); emit('success') }
)
defineExpose({ open })
const beforeClose = (done: () => void) => { if (!saving.value && !uploading.value) done() }
</script>
<style scoped lang="scss">@use './freight.scss';</style>
