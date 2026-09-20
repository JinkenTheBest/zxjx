<template>
  <van-form class="outsourcing-form mobile-business-form-page" @submit="save">
    <header>
      <h2>{{ record ? '编辑' : '新增' }}发料草稿</h2>
      <van-button size="small" native-type="button" @click="$emit('cancel')">
        返回列表
      </van-button>
    </header>
    <section class="outsourcing-card">
      <h3>基本信息</h3>
      <p>发料从默认仓库出库，供应商处的材料不计入仓库现存。</p>
      <van-field
        v-model="form.issueNo"
        label="发料单号"
        :disabled="!!record"
        required
        :rules="required"
      />
      <OutsourcingPicker
        v-model="form.orderId"
        label="外协订单"
        :disabled="!!record"
        :selected-label="record?.orderNo"
        :load="orderOptions"
        @change="form.items = []"
      />
      <van-loading v-if="orderLoading" />
      <p v-if="orderError" role="alert" class="outsourcing-error">
        {{ orderError }}
        <van-button size="small" native-type="button" @click="loadOrder">
          重试
        </van-button>
      </p>
    </section>
    <article
      v-for="(item, index) in form.items"
      :key="index"
      class="outsourcing-card"
    >
      <h3>发料明细 {{ index + 1 }}</h3>
      <OrderItemField
        v-model="item.orderItemId"
        :items="orderItems.filter((x) => x.itemRole === 'INPUT')"
      />
      <van-field
        v-model="item.quantity"
        label="数量"
        type="number"
        required
        :rules="required"
      />
      <van-button
        size="small"
        native-type="button"
        @click="form.items.splice(index, 1)"
      >
        移除明细
      </van-button>
    </article>
    <van-button
      size="small"
      native-type="button"
      @click="
        form.items.push({
          orderItemId: '',
          quantity: '',
          sourceWarehouseCode: 'default',
        })
      "
    >
      添加明细
    </van-button>
    <section class="outsourcing-card">
      <h3>补充信息</h3>
      <van-field
        v-model="form.remark"
        label="备注"
        type="textarea"
        maxlength="500"
        :required="!record"
      />
    </section>
    <p v-if="error" role="alert" class="outsourcing-error">{{ error }}</p>
    <van-button
      type="primary"
      block
      native-type="submit"
      :loading="busy"
      :disabled="orderLoading || !!orderError"
    >
      保存草稿
    </van-button>
  </van-form>
</template>
<script setup lang="ts">
import { reactive, ref, toRef } from 'vue'
import {
  ProjectOutsourcingIssueApi as api,
  type ProjectOutsourcingIssueVO,
  type ProjectOutsourcingIssueCreateReqVO,
} from '@/api/mobileOutsourcing'
import OutsourcingPicker from './OutsourcingPicker.vue'
import OrderItemField from './OrderItemField.vue'
import { orderOptions } from './options'
import { useOrderItems } from './useOrderItems'
import { failure, permitted } from './useOutsourcingRegister'
const props = defineProps<{ record?: ProjectOutsourcingIssueVO }>(),
  emit = defineEmits<{ saved: []; cancel: [] }>()
const form = reactive<ProjectOutsourcingIssueCreateReqVO>({
  issueNo: props.record?.issueNo || '',
  orderId: String(props.record?.orderId || ''),
  requestId: crypto.randomUUID(),
  remark: props.record?.remark || '',
  items:
    props.record?.items?.map((x) => ({
      orderItemId: String(x.orderItemId),
      quantity: String(x.quantity),
      sourceWarehouseCode: 'default',
    })) || [],
})
const {
  items: orderItems,
  loading: orderLoading,
  error: orderError,
  load: loadOrder,
} = useOrderItems(toRef(form, 'orderId'))
const busy = ref(false),
  error = ref(''),
  required = [{ required: true, message: '请填写此项' }]
async function save() {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    if (!permitted('issue', props.record ? 'update' : 'create'))
      throw new Error('没有保存权限')
    if (!form.orderId || !form.items.length)
      throw new Error('请选择订单并添加明细')
    if (!props.record && !form.remark.trim()) throw new Error('请填写备注')
    for (const item of form.items) {
      if (
        !orderItems.value.some(
          (x) => String(x.id) === item.orderItemId && x.itemRole === 'INPUT',
        )
      )
        throw new Error('请选择有效的投入明细')
      if (
        !/^\d+(\.\d{1,4})?$/.test(item.quantity) ||
        Number(item.quantity) <= 0
      )
        throw new Error('发料数量须大于0，最多4位小数')
    }
    if (props.record)
      await api.updateIssue({
        id: props.record.id,
        requestId: form.requestId,
        remark: form.remark || undefined,
        items: form.items,
      })
    else await api.createIssue(form)
    emit('saved')
  } catch (e) {
    error.value = failure(e)
  } finally {
    busy.value = false
  }
}
</script>
