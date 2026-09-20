<template>
  <van-form class="outsourcing-form mobile-business-form-page" @submit="save">
    <header>
      <h2>{{ record ? '编辑' : '新增' }}外协订单</h2>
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
        v-model="form.orderNo"
        label="外协单号"
        required
        :rules="required"
      />
      <ProjectSelectField
        v-model="form.projectId"
        label="项目"
        @update:model-value="form.planApprovalId = ''"
      />
      <OutsourcingPicker
        v-model="form.planApprovalId"
        label="外协计划"
        :selected-label="
          form.planApprovalId === record?.planApprovalId
            ? record?.planApprovalNo
            : ''
        "
        :disabled="!form.projectId"
        :load="(page, keyword) => planOptions(form.projectId, page, keyword)"
      />
      <OutsourcingPicker
        v-model="form.vendorId"
        label="供应商"
        :selected-label="
          form.vendorId === record?.vendorId ? record?.vendorNameSnapshot : ''
        "
        :load="vendorOptions"
      />
      <label class="outsourcing-select">
        <span>外协类型</span>
        <select v-model="form.orderType" @change="resetItems">
          <option value="PROCESSING">外协加工</option>
          <option value="REPAIR">外协返修</option>
        </select>
      </label>
      <van-field v-model="form.plannedStartDate" type="date" label="计划开始" />
      <van-field v-model="form.plannedEndDate" type="date" label="计划结束" />
    </section>
    <article
      v-for="(item, index) in form.items"
      :key="item.id"
      class="outsourcing-card"
    >
      <h3>
        {{ index + 1 }} · {{ item.itemRole === 'INPUT' ? '投入' : '产出' }}
      </h3>
      <template
        v-if="form.orderType === 'REPAIR' && item.itemRole === 'OUTPUT'"
      >
        <p>返修产出与对应投入使用同一物料和数量。</p>
        <label class="outsourcing-select">
          <span>配对投入</span>
          <select v-model="item.returnOfItemId" @change="syncPairs">
            <option value="">请选择投入</option>
            <option
              v-for="(input, i) in inputs"
              :key="input.id"
              :value="input.id"
            >
              投入 {{ i + 1 }} · {{ input.materialNameSnapshot || '已选物料' }}
            </option>
          </select>
        </label>
      </template>
      <template v-else>
        <MaterialSelectField
          v-model="item.materialId"
          label="物料"
          @select="item.materialNameSnapshot = $event.materialName"
          @update:model-value="syncPairs"
        />
        <van-field
          v-model="item.plannedQuantity"
          label="计划数量"
          type="number"
          required
          :rules="required"
          @update:model-value="syncPairs"
        />
      </template>
      <label class="outsourcing-select">
        <span>结算依据</span>
        <select v-model="item.settlementBasis">
          <option value="FIXED">固定</option>
          <option value="PROCESSED_OUTPUT">加工产出</option>
          <option value="REPAIRED_RETURN">返修返回</option>
        </select>
      </label>
      <van-field
        v-model="item.taxIncludedUnitPrice"
        label="含税单价"
        type="number"
      />
      <van-field v-model="item.taxRate" label="税率%" type="number" />
      <van-field v-model="item.remark" label="明细备注" />
      <van-button size="small" native-type="button" @click="remove(index)">
        移除此明细
      </van-button>
    </article>
    <div class="outsourcing-actions">
      <van-button size="small" native-type="button" @click="addInput">
        {{ form.orderType === 'REPAIR' ? '添加返修配对' : '添加投入' }}
      </van-button>
      <van-button
        v-if="form.orderType === 'PROCESSING'"
        size="small"
        native-type="button"
        @click="add('OUTPUT')"
      >
        添加产出
      </van-button>
    </div>
    <section class="outsourcing-card">
      <h3>补充信息</h3>
      <van-field
        v-model="form.remark"
        label="备注"
        type="textarea"
        maxlength="500"
      />
    </section>
    <p v-if="error" class="outsourcing-error" role="alert">{{ error }}</p>
    <van-button block type="primary" native-type="submit" :loading="busy">
      保存草稿
    </van-button>
  </van-form>
</template>
<script setup lang="ts">
import { reactive, computed, ref } from 'vue'
import { formatDisplayDate } from '@/utils/dateDisplay'
import {
  ProjectOutsourcingOrderApi as api,
  type ProjectOutsourcingOrderVO,
  type ProjectOutsourcingOrderItemVO,
  type ProjectOutsourcingOrderSaveReqVO,
} from '@/api/mobileOutsourcing'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import MaterialSelectField from '@/components/MaterialSelectField.vue'
import OutsourcingPicker from './OutsourcingPicker.vue'
import { vendorOptions, planOptions } from './options'
import { failure, permitted } from './useOutsourcingRegister'
const props = defineProps<{ record?: ProjectOutsourcingOrderVO }>(),
  emit = defineEmits<{ saved: []; cancel: [] }>()
let alias = 1
const form = reactive<
  Omit<ProjectOutsourcingOrderSaveReqVO, 'items'> & {
    items: ProjectOutsourcingOrderItemVO[]
  }
>({
  id: props.record?.id,
  orderNo: props.record?.orderNo || '',
  projectId: String(props.record?.projectId || ''),
  planApprovalId: String(props.record?.planApprovalId || ''),
  vendorId: String(props.record?.vendorId || ''),
  orderType: props.record?.orderType || 'PROCESSING',
  plannedStartDate: formatDisplayDate(props.record?.plannedStartDate, ''),
  plannedEndDate: formatDisplayDate(props.record?.plannedEndDate, ''),
  remark: props.record?.remark || '',
  items: structuredClone(props.record?.items || []).map((x) => ({
    ...x,
    id: String(x.id),
    materialId: String(x.materialId),
    plannedQuantity: String(x.plannedQuantity),
    taxIncludedUnitPrice: String(x.taxIncludedUnitPrice),
    taxRate: String(x.taxRate),
    returnOfItemId: x.returnOfItemId ? String(x.returnOfItemId) : undefined,
  })),
})
const inputs = computed(() => form.items.filter((x) => x.itemRole === 'INPUT')),
  busy = ref(false),
  error = ref(''),
  required = [{ required: true, message: '请填写此项' }]
function add(role: 'INPUT' | 'OUTPUT') {
  let id = String(alias++)
  while (form.items.some((x) => x.id === id)) id = String(alias++)
  const item: ProjectOutsourcingOrderItemVO = {
    id,
    orderId: form.id || '',
    itemRole: role,
    materialId: '',
    plannedQuantity: '1',
    settlementBasis: role === 'OUTPUT' ? 'PROCESSED_OUTPUT' : 'FIXED',
    taxIncludedUnitPrice: '0',
    taxRate: '0',
    cancelledQuantity: '0',
    settlementQuantity: '0',
  }
  form.items.push(item)
  return item
}
function addInput() {
  const input = add('INPUT')
  if (form.orderType === 'REPAIR') {
    input.settlementBasis = 'REPAIRED_RETURN'
    const output = add('OUTPUT')
    output.returnOfItemId = input.id
    output.settlementBasis = 'FIXED'
    syncPairs()
  }
}
function syncPairs() {
  if (form.orderType !== 'REPAIR') return
  form.items
    .filter((x) => x.itemRole === 'OUTPUT')
    .forEach((output) => {
      const input = inputs.value.find((x) => x.id === output.returnOfItemId)
      if (input) {
        output.materialId = input.materialId
        output.plannedQuantity = input.plannedQuantity
      }
    })
}
function remove(index: number) {
  const item = form.items[index]
  form.items = form.items.filter(
    (x) =>
      x !== item &&
      !(
        form.orderType === 'REPAIR' &&
        (x.returnOfItemId === item.id || x.id === item.returnOfItemId)
      ),
  )
}
function resetItems() {
  form.items = []
  addInput()
  if (form.orderType === 'PROCESSING') add('OUTPUT')
}
if (!props.record) resetItems()
async function save() {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    if (!permitted('order', props.record ? 'update' : 'create'))
      throw new Error('没有保存权限')
    if (!form.projectId || !form.planApprovalId || !form.vendorId)
      throw new Error('请选择项目、已审批外协计划和供应商')
    syncPairs()
    if (
      !inputs.value.length ||
      !form.items.some((x) => x.itemRole === 'OUTPUT') ||
      form.items.length > 50
    )
      throw new Error('需有投入和产出，明细最多50条')
    for (const item of form.items) {
      if (
        !item.materialId ||
        !/^\d+(\.\d{1,4})?$/.test(item.plannedQuantity) ||
        Number(item.plannedQuantity) <= 0
      )
        throw new Error('请选择物料并填写大于0的数量（最多4位小数）')
      if (
        !/^\d+(\.\d{1,2})?$/.test(item.taxIncludedUnitPrice) ||
        !/^\d+(\.\d{1,4})?$/.test(item.taxRate) ||
        Number(item.taxRate) > 100
      )
        throw new Error('单价最多2位小数，税率应为0至100（最多4位小数）')
    }
    if (form.orderType === 'REPAIR') {
      const outputs = form.items.filter((x) => x.itemRole === 'OUTPUT')
      if (
        outputs.length !== inputs.value.length ||
        new Set(outputs.map((x) => x.returnOfItemId)).size !==
          inputs.value.length ||
        outputs.some(
          (x) => !inputs.value.some((i) => i.id === x.returnOfItemId),
        )
      )
        throw new Error('返修投入与产出必须一一配对')
    }
    const data = {
      ...form,
      plannedStartDate: form.plannedStartDate || undefined,
      plannedEndDate: form.plannedEndDate || undefined,
      items: form.items.map(
        ({
          id,
          itemRole,
          returnOfItemId,
          materialId,
          plannedQuantity,
          settlementBasis,
          taxIncludedUnitPrice,
          taxRate,
          remark,
        }) => ({
          id,
          itemRole,
          returnOfItemId,
          materialId,
          plannedQuantity,
          settlementBasis,
          taxIncludedUnitPrice,
          taxRate,
          remark,
        }),
      ),
    }
    if (props.record) await api.updateOrder(data)
    else await api.createOrder(data)
    emit('saved')
  } catch (e) {
    error.value = failure(e)
  } finally {
    busy.value = false
  }
}
</script>
