<template>
  <van-form class="outsourcing-form mobile-business-form-page" @submit="save">
    <header>
      <h2>{{ record ? '编辑' : '新增' }}供应商</h2>
      <van-button
        size="small"
        native-type="button"
        :disabled="busy"
        @click="$emit('cancel')"
      >
        返回列表
      </van-button>
    </header>
    <section class="outsourcing-card">
      <h3>基本信息</h3>
      <van-field
        v-model="form.vendorCode"
        label="供应商编码"
        required
        :rules="required"
        maxlength="64"
      />
      <van-field
        v-model="form.name"
        label="供应商名称"
        required
        :rules="required"
        maxlength="200"
      />
      <van-field v-model="form.contactName" label="联系人" />
      <van-field v-model="form.contactPhone" label="联系电话" />
      <van-field v-model="form.taxNumber" label="税号" />
      <van-field
        v-model="form.defaultTaxRate"
        label="默认税率%"
        type="number"
      />
      <van-field
        v-model="form.remark"
        label="备注"
        type="textarea"
        maxlength="500"
      />
    </section>
    <p v-if="error" role="alert" class="outsourcing-error">{{ error }}</p>
    <van-button type="primary" block native-type="submit" :loading="busy">
      保存
    </van-button>
  </van-form>
</template>
<script setup lang="ts">
import { reactive, ref } from 'vue'
import {
  ProjectOutsourcingVendorApi as api,
  type ProjectOutsourcingVendorVO,
} from '@/api/mobileOutsourcing'
import { failure, permitted } from './useOutsourcingRegister'
const props = defineProps<{ record?: ProjectOutsourcingVendorVO }>(),
  emit = defineEmits<{ saved: []; cancel: [] }>()
const form = reactive({
  id: props.record?.id,
  vendorCode: props.record?.vendorCode || '',
  name: props.record?.vendorName || '',
  contactName: props.record?.contactName || '',
  contactPhone: props.record?.contactPhone || '',
  taxNumber: props.record?.taxNumber || '',
  defaultTaxRate: String(props.record?.defaultTaxRate ?? '0'),
  remark: props.record?.remark || '',
})
const busy = ref(false),
  error = ref(''),
  required = [{ required: true, message: '请填写此项' }]
async function save() {
  if (busy.value) return
  error.value = ''
  busy.value = true
  try {
    if (!permitted('vendor', props.record ? 'update' : 'create'))
      throw new Error('没有保存权限')
    if (
      !/^\d+(\.\d{1,4})?$/.test(form.defaultTaxRate) ||
      Number(form.defaultTaxRate) > 100
    )
      throw new Error('税率应为0至100，最多4位小数')
    if (props.record) await api.updateVendor(form)
    else await api.createVendor(form)
    emit('saved')
  } catch (e) {
    error.value = failure(e)
  } finally {
    busy.value = false
  }
}
</script>
