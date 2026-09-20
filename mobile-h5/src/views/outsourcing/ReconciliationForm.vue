<template>
  <van-form class="outsourcing-form mobile-business-form-page" @submit="save">
    <header>
      <h2>{{ record ? '编辑' : '新增' }}对账草稿</h2>
      <van-button size="small" native-type="button" @click="$emit('cancel')">
        返回列表
      </van-button>
    </header>
    <section class="outsourcing-card">
      <h3>基本信息</h3>
      <van-field
        v-model="form.reconciliationNo"
        label="对账单号"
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
        @change="form.losses = []"
      />
      <van-loading v-if="orderLoading" />
      <p v-if="orderError" class="outsourcing-error" role="alert">
        {{ orderError }}
        <van-button size="small" native-type="button" @click="loadOrder">
          重试
        </van-button>
      </p>
    </section>
    <h3>损耗明细</h3>
    <p>无损耗可不添加。服务费用由原业务接口按订单及实际收货计算。</p>
    <article
      v-for="(loss, index) in form.losses"
      :key="index"
      class="outsourcing-card"
    >
      <OrderItemField
        v-model="loss.orderItemId"
        :items="orderItems.filter((x) => x.itemRole === 'INPUT')"
      />
      <van-field
        v-model="loss.quantity"
        label="损耗数量"
        type="number"
        required
        :rules="required"
      />
      <label class="outsourcing-select">
        <span>责任方</span>
        <select v-model="loss.responsibility">
          <option value="COMPANY">公司</option>
          <option value="VENDOR">供应商</option>
        </select>
      </label>
      <van-field
        v-model="loss.reason"
        label="损耗原因"
        required
        :rules="required"
        maxlength="500"
      />
      <van-button
        size="small"
        native-type="button"
        @click="form.losses.splice(index, 1)"
      >
        移除损耗
      </van-button>
    </article>
    <van-button
      size="small"
      native-type="button"
      @click="
        form.losses.push({
          orderItemId: '',
          quantity: '',
          responsibility: 'COMPANY',
          reason: '',
        })
      "
    >
      添加损耗
    </van-button>
    <section class="outsourcing-card">
      <h3>补充信息</h3>
      <van-field
        v-model="form.adjustmentAmount"
        label="调整金额"
        placeholder="正数增加应付，负数扣减"
      />
      <van-field
        v-model="form.adjustmentReason"
        label="调整原因"
        type="textarea"
        maxlength="500"
      />
      <van-field
        v-model="form.remark"
        label="备注"
        type="textarea"
        :required="!record"
        maxlength="500"
      />
    </section>
    <p v-if="error" class="outsourcing-error" role="alert">{{ error }}</p>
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
  ProjectOutsourcingReconciliationApi as api,
  type ProjectOutsourcingReconciliationVO,
  type ProjectOutsourcingReconciliationCreateReqVO,
  type ProjectOutsourcingReconciliationLossReqVO,
} from '@/api/mobileOutsourcing'
import OutsourcingPicker from './OutsourcingPicker.vue'
import OrderItemField from './OrderItemField.vue'
import { orderOptions } from './options'
import { useOrderItems } from './useOrderItems'
import { failure, permitted } from './useOutsourcingRegister'
const props = defineProps<{ record?: ProjectOutsourcingReconciliationVO }>(),
  emit = defineEmits<{ saved: []; cancel: [] }>()
const form = reactive<
  ProjectOutsourcingReconciliationCreateReqVO & {
    losses: ProjectOutsourcingReconciliationLossReqVO[]
  }
>({
  reconciliationNo: props.record?.reconciliationNo || '',
  orderId: String(props.record?.orderId || ''),
  requestId: crypto.randomUUID(),
  remark: props.record?.remark || '',
  adjustmentAmount: String(props.record?.adjustmentAmount ?? '0.00'),
  adjustmentReason:
    props.record?.charges?.find((x) => x.chargeType === 'OTHER_ADJUSTMENT')
      ?.remark || '',
  losses:
    props.record?.losses?.map((x) => ({
      orderItemId: String(x.orderItemId),
      quantity: String(x.quantity),
      responsibility: x.responsibility,
      reason: x.reason,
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
    if (!permitted('reconciliation', props.record ? 'update' : 'create'))
      throw new Error('没有保存权限')
    if (!form.orderId) throw new Error('请选择订单')
    if (!props.record && !form.remark.trim()) throw new Error('请填写备注')
    if (!/^[+-]?\d+(\.\d{1,2})?$/.test(form.adjustmentAmount || ''))
      throw new Error('调整金额最多2位小数')
    if (Number(form.adjustmentAmount) !== 0 && !form.adjustmentReason?.trim())
      throw new Error('调整金额非零时必须填写原因')
    for (const loss of form.losses) {
      if (
        !orderItems.value.some(
          (x) => String(x.id) === loss.orderItemId && x.itemRole === 'INPUT',
        )
      )
        throw new Error('请选择有效投入明细')
      if (
        !/^\d+(\.\d{1,4})?$/.test(loss.quantity) ||
        Number(loss.quantity) <= 0
      )
        throw new Error('损耗数量必须大于0，最多4位小数')
    }
    if (props.record)
      await api.updateReconciliation({
        id: props.record.id,
        requestId: form.requestId,
        remark: form.remark || undefined,
        losses: form.losses,
        adjustmentAmount: form.adjustmentAmount,
        adjustmentReason: form.adjustmentReason,
      })
    else await api.createReconciliation(form)
    emit('saved')
  } catch (e) {
    error.value = failure(e)
  } finally {
    busy.value = false
  }
}
</script>
