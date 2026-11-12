<script setup lang="ts">
import BusinessDatePicker from '@/components/BusinessDatePicker.vue'
import { computed, reactive, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'

import { createCustomer, getCustomer, updateCustomer } from '@/api/customers'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { eventValue, formatDate, today } from '@/domain/businessDisplay'
import { normalizeLongId } from '@/domain/longId'
import { navigateBack } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'

const customerId = ref('')
const loading = ref(false)
const saving = ref(false)
const ready = ref(false)
const error = ref('')
const form = reactive({ customerName: '', customerDate: today() })

const editing = computed(() => Boolean(customerId.value))
const requiredPermission = computed(() => editing.value ? 'project:customer:update' : 'project:customer:create')
const allowed = computed(() => decidePermission(requiredPermission.value))

const load = async () => {
  if (!await requireSession()) return
  error.value = ''
  if (allowed.value !== 'allowed') {
    error.value = `客户表单加载：当前账号没有${editing.value ? '修改' : '新增'}权限`
    return
  }
  if (!editing.value) {
    ready.value = true
    return
  }
  loading.value = true
  try {
    const item = await getCustomer(customerId.value)
    form.customerName = item.customerName
    form.customerDate = formatDate(item.customerDate).replace('—', '')
    ready.value = true
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '客户编辑加载：读取失败，请重试'
  } finally {
    loading.value = false
  }
}

const cancel = async () => {
  if (!saving.value) await navigateBack()
}

const save = async () => {
  if (saving.value || loading.value || !ready.value) return
  if (allowed.value !== 'allowed') {
    error.value = `客户保存：当前账号没有${editing.value ? '修改' : '新增'}权限`
    return
  }
  const name = form.customerName.trim()
  const date = formatDate(form.customerDate).replace('—', '')
  if (!name || !date || date !== form.customerDate) {
    error.value = '客户保存：请填写客户名称和有效的客户创建日期'
    return
  }
  saving.value = true
  error.value = ''
  try {
    if (editing.value) {
      const updated = await updateCustomer({ id: customerId.value, customerName: name, customerDate: date })
      if (updated !== true) throw new Error('客户修改：服务未确认修改成功')
    } else {
      const createdId = normalizeLongId(await createCustomer({ customerName: name, customerDate: date }))
      if (!createdId) throw new Error('客户新增：服务未返回有效客户编号')
    }
    uni.showToast({ title: editing.value ? '客户已更新' : '客户已新增', icon: 'success' })
    await navigateBack()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '客户保存：保存失败，请重试'
  } finally {
    saving.value = false
  }
}

onLoad((query) => {
  customerId.value = normalizeLongId(query?.id) || ''
  void load()
})
</script>

<template>
  <view class="business-page customer-form-page secondary-page">
    <PageHeader :title="editing ? '编辑客户' : '新增客户'" eyebrow="CUSTOMER FORM" back />
    <BusinessState v-if="allowed === 'denied'" type="denied" title="无客户操作权限" :description="error" />
    <BusinessState v-else-if="loading" type="loading" title="客户资料加载中" />
    <BusinessState v-else-if="error && !ready" type="error" title="客户表单加载失败" :description="error" @click="load" />
    <view v-else class="form-card zx-card">
      <text class="form-card__title">客户基本信息</text>
      <text class="section-note">客户名称不可重复，创建日期默认当天，可按实际情况调整。</text>
      <label class="form-field">
        <text>客户名称 *</text>
        <input v-model="form.customerName" maxlength="255" placeholder="请输入客户名称" />
      </label>
      <label class="form-field">
        <text>客户创建日期 *</text>
        <BusinessDatePicker :value="form.customerDate" @change="form.customerDate=eventValue($event)">
          <view class="picker-like">{{ form.customerDate || '请选择创建日期' }}</view>
        </BusinessDatePicker>
      </label>
      <text v-if="error" class="form-error">{{ error }}</text>
      <view class="form-actions">
        <button class="secondary-submit" :disabled="saving" @click="cancel">取消</button>
        <button class="primary-submit" :disabled="saving || !ready" @click="save">{{ saving ? '保存中…' : '保存客户' }}</button>
      </view>
    </view>
  </view>
</template>

<style scoped lang="scss">
.customer-form-page{padding-bottom:60rpx}.picker-like{display:flex;height:82rpx;align-items:center;padding:0 22rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;background:#fff;color:var(--zx-color-title);font-size:25rpx}.form-actions{display:grid;grid-template-columns:1fr 1.5fr;gap:14rpx}.form-actions button{width:100%}.form-actions .secondary-submit,.form-actions .primary-submit{margin-top:24rpx}.primary-submit{border:0}
</style>
