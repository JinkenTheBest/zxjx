<template>
  <Dialog v-model="visible" :title="customerId ? '编辑客户' : '新增客户'" width="min(520px, calc(100vw - 32px))" @close="close">
    <div class="customer-form-intro"><span class="customer-eyebrow">CUSTOMER PROFILE</span><h3>客户基本信息</h3><p>客户名称不可重复，创建日期默认当天，可按实际情况调整。</p></div>
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon class="mb-16px" />
    <el-form v-loading="loading" class="customer-form-section" :model="form" label-width="110px" :disabled="loading || saving || !ready">
      <el-form-item label="客户名称" required>
        <el-input v-model="form.customerName" maxlength="255" placeholder="请输入客户名称" />
      </el-form-item>
      <el-form-item label="客户创建日期" required>
        <el-date-picker v-model="form.customerDate" type="date" value-format="YYYY-MM-DD" placeholder="请选择创建日期" class="!w-full" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button :disabled="saving" @click="close">取消</el-button>
      <el-button type="primary" :loading="saving" :disabled="loading || !ready" @click="submitForm">保存</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { ProjectCustomerApi } from '@/api/project/customer'
import { formatDisplayDate } from '@/utils/dateDisplay'
import { checkPermi } from '@/utils/permission'
import { customerError } from './customerError'

const emit = defineEmits(['success'])
const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const ready = ref(false)
const error = ref('')
const customerId = ref<string>()
const form = reactive({ customerName: '', customerDate: '' })
let generation = 0
const close = () => {
  generation++
  visible.value = false
  ready.value = false
  loading.value = false
  saving.value = false
}
const open = async (id?: string) => {
  const current = ++generation
  customerId.value = id
  visible.value = true
  error.value = ''
  loading.value = false
  saving.value = false
  ready.value = false
  Object.assign(form, { customerName: '', customerDate: formatDisplayDate(new Date(), '') })
  if (!checkPermi([id ? 'project:customer:update' : 'project:customer:create'])) {
    error.value = '客户表单加载失败：没有操作权限'
    return
  }
  if (!id) { ready.value = true; return }
  loading.value = true
  try {
    const data = await ProjectCustomerApi.getCustomer(id)
    if (current !== generation) return
    Object.assign(form, { customerName: data.customerName, customerDate: formatDisplayDate(data.customerDate, '') })
    ready.value = true
  } catch (cause) {
    if (current === generation) error.value = customerError('客户编辑加载失败', cause)
  } finally {
    if (current === generation) loading.value = false
  }
}
const submitForm = async () => {
  if (saving.value || loading.value || !ready.value) return
  if (!checkPermi([customerId.value ? 'project:customer:update' : 'project:customer:create'])) {
    error.value = '客户保存失败：没有操作权限'
    return
  }
  if (!form.customerName.trim() || !formatDisplayDate(form.customerDate, '')) {
    error.value = '客户保存失败：请填写客户名称和有效的客户创建日期'
    return
  }
  const current = generation
  const payload = { customerName: form.customerName, customerDate: form.customerDate }
  saving.value = true
  error.value = ''
  try {
    if (customerId.value) {
      const result = await ProjectCustomerApi.updateCustomer({ id: customerId.value, ...payload })
      if (result !== true) throw new Error('客户修改未成功')
    } else {
      const id = await ProjectCustomerApi.createCustomer(payload)
      if (id == null || id === '') throw new Error('客户新增未成功')
    }
    if (current !== generation) return
    message.success('客户保存成功')
    close()
    emit('success')
  } catch (cause) {
    if (current === generation) error.value = customerError('客户保存失败', cause)
  } finally {
    if (current === generation) saving.value = false
  }
}
defineExpose({ open })
</script>

<style scoped lang="scss">
@use './customer.scss';
</style>
