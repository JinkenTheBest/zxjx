<template>
  <van-form class="outsourcing-form mobile-business-form-page" @submit="save">
    <header>
      <h2>{{ record ? '编辑' : '新增' }}收货草稿</h2>
      <van-button size="small" native-type="button" @click="$emit('cancel')">
        返回列表
      </van-button>
    </header>
    <section class="outsourcing-card">
      <h3>基本信息</h3>
      <p>收回的成品、维修件及余料入默认仓库；材料耗用只登记外协记录。</p>
      <van-field
        v-model="form.receiptNo"
        label="收货单号"
        :disabled="!!record"
        required
        :rules="required"
      />
      <OutsourcingPicker
        v-model="form.orderId"
        label="外协订单"
        :disabled="!!record"
        :selected-label="record?.orderNo"
        :load="receiptOrderOptions"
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
      <h3>收货明细 {{ index + 1 }}</h3>
      <label class="outsourcing-select">
        <span>收货类型</span>
        <select
          v-model="item.itemType"
          @change="Object.assign(item, { consumptions: [], orderItemId: '' })"
        >
          <option value="PROCESSED_OUTPUT">加工产出</option>
          <option value="INPUT_CONSUMPTION">投入消耗</option>
          <option value="UNUSED_INPUT_RETURN">余料退回</option>
          <option value="REPAIRED_RETURN">返修返回</option>
        </select>
      </label>
      <OrderItemField v-model="item.orderItemId" :items="orderItems" />
      <van-field
        v-model="item.quantity"
        label="数量"
        type="number"
        required
        :rules="required"
      />
      <template v-if="item.itemType === 'PROCESSED_OUTPUT'">
        <h4>投入批次消耗映射</h4>
        <section v-for="(mapping, i) in item.consumptions" :key="i">
          <OutsourcingPicker
            v-model="mapping.issueItemId"
            label="发料批次"
            :disabled="!form.orderId"
            :load="
              (page, keyword) => issueItemOptions(form.orderId, page, keyword)
            "
          />
          <van-field
            v-model="mapping.quantity"
            label="消耗数量"
            type="number"
          />
          <van-button
            size="small"
            native-type="button"
            @click="item.consumptions?.splice(i, 1)"
          >
            移除映射
          </van-button>
        </section>
        <van-button
          size="small"
          native-type="button"
          @click="
            (item.consumptions ||= []).push({ issueItemId: '', quantity: '' })
          "
        >
          添加投入批次
        </van-button>
      </template>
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
          itemType: 'PROCESSED_OUTPUT',
          quantity: '',
          targetWarehouseCode: 'default',
          consumptions: [],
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
        required
        :rules="required"
        maxlength="500"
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
  ProjectOutsourcingReceiptApi as api,
  type ProjectOutsourcingReceiptVO,
  type ProjectOutsourcingReceiptCreateReqVO,
} from '@/api/mobileOutsourcing'
import OutsourcingPicker from './OutsourcingPicker.vue'
import OrderItemField from './OrderItemField.vue'
import { receiptOrderOptions, issueItemOptions } from './options'
import { useOrderItems } from './useOrderItems'
import { failure, permitted } from './useOutsourcingRegister'
const props = defineProps<{ record?: ProjectOutsourcingReceiptVO }>(),
  emit = defineEmits<{ saved: []; cancel: [] }>()
const form = reactive<ProjectOutsourcingReceiptCreateReqVO>({
  receiptNo: props.record?.receiptNo || '',
  orderId: String(props.record?.orderId || ''),
  requestId: crypto.randomUUID(),
  remark: props.record?.remark || '',
  items:
    props.record?.items?.map((x) => ({
      orderItemId: String(x.orderItemId),
      itemType: x.itemType,
      quantity: String(x.quantity),
      targetWarehouseCode: 'default',
      consumptions: (props.record?.consumptionMappings || [])
        .filter((m) => String(m.outputReceiptItemId) === String(x.id))
        .map((m) => ({
          issueItemId: String(m.sourceIssueItemId),
          quantity: String(m.quantity),
        })),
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
function quantity(value: string) {
  if (!/^\d+(\.\d{1,4})?$/.test(value) || Number(value) <= 0)
    throw new Error('数量须大于0，最多4位小数')
  const [whole, part = ''] = value.split('.')
  return BigInt(whole) * 10000n + BigInt(part.padEnd(4, '0'))
}
async function save() {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    if (!permitted('receipt', props.record ? 'update' : 'create'))
      throw new Error('没有保存权限')
    if (!form.orderId || !form.items.length)
      throw new Error('请选择订单并添加收货明细')
    let consumed = 0n,
      mapped = 0n
    for (const item of form.items) {
      if (!orderItems.value.some((x) => String(x.id) === item.orderItemId))
        throw new Error('请选择有效订单明细')
      const qty = quantity(item.quantity)
      if (item.itemType === 'INPUT_CONSUMPTION') consumed += qty
      if (item.itemType === 'PROCESSED_OUTPUT') {
        if (!item.consumptions?.length)
          throw new Error('加工产出必须添加投入批次映射')
        for (const mapping of item.consumptions) {
          if (!mapping.issueItemId) throw new Error('请选择投入发料批次')
          mapped += quantity(mapping.quantity)
        }
      }
    }
    if (consumed !== mapped)
      throw new Error('投入消耗数量须等于产出的投入批次映射合计')
    const items = form.items.map((x) => ({
      ...x,
      targetWarehouseCode:
        x.itemType === 'INPUT_CONSUMPTION' ? undefined : 'default',
      consumptions:
        x.itemType === 'PROCESSED_OUTPUT' ? x.consumptions : undefined,
    }))
    if (props.record)
      await api.updateReceipt({
        id: props.record.id,
        requestId: form.requestId,
        remark: form.remark,
        items,
      })
    else await api.createReceipt({ ...form, items })
    emit('saved')
  } catch (e) {
    error.value = failure(e)
  } finally {
    busy.value = false
  }
}
</script>
