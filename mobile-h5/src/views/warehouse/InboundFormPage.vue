<template>
  <main class="warehouse-page warehouse-page-with-actions">
    <van-nav-bar
      :title="sourceId ? '编辑入库草稿' : '新增入库'"
      left-arrow
      @click-left="!saving && goBack(router)"
    />
    <div class="warehouse-content">
      <header class="warehouse-overview">
        <p class="warehouse-eyebrow">仓库作业</p>
        <h1>{{ sourceId ? '编辑入库草稿' : '新增入库' }}</h1>
        <p class="warehouse-supporting">选择项目与验收批次，核对每条物料的数量和单价。</p>
        <div class="warehouse-overview-metrics">
          <div>
            <span>入库明细</span>
            <strong>{{ form.items.length }}</strong>
          </div>
          <div>
            <span>当前阶段</span>
            <strong>草稿</strong>
          </div>
        </div>
      </header>
      <p v-if="error" class="warehouse-error" role="alert">{{ error }}</p>
      <van-loading v-if="loading" vertical>加载草稿</van-loading>
      <van-button v-if="!ready && !loading" @click="initialize">重新加载</van-button>
      <van-form v-if="ready" @submit="save">
        <section class="warehouse-form-section">
          <h3>基本信息</h3>
          <van-field
            v-model="form.inboundNo"
            label="入库单号"
            required
            :rules="[{ required: true, message: '请填写入库单号' }]"
          />
          <ProjectSelectField
            v-model="form.projectId"
            required
            :disabled="saving"
            @change="projectChanged"
          />
          <van-field label="入库日期" required>
            <template #input><input v-model="form.inboundDate" type="date" /></template>
          </van-field>
          <van-field v-model="form.deliveryUnit" label="交货单位" />
          <van-field v-model="form.remark" label="备注" type="textarea" />
        </section>
        <p v-if="capacityError" class="warehouse-error">
          {{ capacityError }}
          <van-button size="small" @click="loadCapacity">重试</van-button>
        </p>
        <van-loading v-if="capacityLoading">加载验收批次</van-loading>
        <section v-for="(item, index) in form.items" :key="index" class="warehouse-form-section">
          <h3>入库明细 {{ index + 1 }}</h3>
          <van-field label="验收批次" required>
            <template #input>
              <select v-model="item.acceptanceRecordId" :disabled="capacityLoading">
                <option value="">请选择验收批次</option>
                <option
                  v-for="batch in capacities"
                  :key="batch.acceptanceRecordId"
                  :value="String(batch.acceptanceRecordId)"
                >
                  {{ batch.acceptanceNo }}（可入库 {{ formatDisplayNumber(batch.availableQty) }}）
                </option>
              </select>
            </template>
          </van-field>
          <MaterialSelectField
            v-model="item.materialId"
            required
            @select="(material) => applyMaterial(index, material)"
          />
          <van-field
            v-model="item.productName"
            label="成品名称"
            required
            :rules="[{ required: true, message: '请填写成品名称' }]"
          />
          <van-field v-model="item.specModel" label="规格型号" />
          <van-field v-model="item.unit" label="单位" />
          <van-field v-model="item.qty" label="入库数量" type="number" required />
          <van-field v-model="item.unitPrice" label="单价" type="number" />
          <van-field v-model="item.remark" label="明细备注" />
          <div class="warehouse-actions">
            <van-button
              v-if="form.items.length > 1"
              size="small"
              type="danger"
              plain
              @click="form.items.splice(index, 1)"
            >
              移除明细
            </van-button>
          </div>
        </section>
        <van-button block plain type="primary" @click="form.items.push(emptyItem())">
          添加明细
        </van-button>
        <section class="warehouse-card">
          <CustomFieldsEditor v-model="form.customData" v-model:valid="customValid" />
        </section>
        <footer class="warehouse-fixed-actions">
          <van-button :disabled="saving" @click="goBack(router)">取消</van-button>
          <van-button
            native-type="submit"
            type="primary"
            :loading="saving"
            :disabled="capacityLoading || !!capacityError"
          >
            保存草稿
          </van-button>
        </footer>
      </van-form>
    </div>
  </main>
</template>
<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showSuccessToast } from 'vant'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import MaterialSelectField from '@/components/MaterialSelectField.vue'
import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import type { MaterialOption } from '@/api/mobileMaterial'
import type { AcceptanceInboundCapacity, ProductInboundItemReq } from '@/api/mobileAcceptance'
import {
  inboundGet,
  inboundCreate,
  inboundUpdate,
  inboundCapacity,
  type InboundSave
} from '@/api/mobileWarehouse'
import { normalizeLongId } from '@/api/mobileReport'
import { hasStoredPermission } from '@/utils/permissions'
import './warehouse.css'
import { formatDisplayDate } from '@/utils/dateDisplay'
const route = useRoute(),
  router = useRouter(),
  sourceId = String(route.params.id || '')
const emptyItem = (): ProductInboundItemReq => ({
  acceptanceRecordId: '',
  materialId: '',
  productName: '',
  specModel: '',
  unit: '',
  qty: '',
  unitPrice: '',
  remark: ''
})
const now = new Date(),
  localDate = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
const form = ref<InboundSave>({
  inboundNo: '',
  projectId: '',
  inboundDate: localDate,
  deliveryUnit: '',
  warehouseCode: 'default',
  warehouseName: '默认仓库',
  remark: '',
  customData: {},
  items: [emptyItem()]
})
const loading = ref(false),
  ready = ref(false),
  error = ref(''),
  saving = ref(false),
  customValid = ref(true),
  capacities = ref<AcceptanceInboundCapacity[]>([]),
  capacityLoading = ref(false),
  capacityError = ref('')
let capacitySequence = 0
const loadCapacity = async () => {
  const current = ++capacitySequence
  capacities.value = []
  capacityError.value = ''
  if (!form.value.projectId) {
    capacityLoading.value = false
    return
  }
  capacityLoading.value = true
  try {
    const result = await inboundCapacity(form.value.projectId)
    if (current === capacitySequence) capacities.value = result
  } catch (e) {
    if (current === capacitySequence)
      capacityError.value = e instanceof Error ? e.message : '验收批次加载失败'
  } finally {
    if (current === capacitySequence) capacityLoading.value = false
  }
}
const projectChanged = () => {
  form.value.items = [emptyItem()]
  void loadCapacity()
}
const applyMaterial = (index: number, material: MaterialOption) => {
  const item = form.value.items[index]
  item.productName = material.materialName
  if (material.referencePrice != null) item.unitPrice = String(material.referencePrice)
}
const initialize = async () => {
  loading.value = true
  error.value = ''
  ready.value = false
  try {
    if (sourceId) {
      const data = await inboundGet(sourceId)
      if (data.status !== 'draft') throw new Error('仅草稿可以编辑')
      const inboundDate = formatDisplayDate(data.inboundDate, '')
      if (!inboundDate) throw new Error('入库日期无效，请核对原单据后重新加载')
      form.value = {
        ...data,
        inboundDate,
        projectId: String(data.projectId),
        items: data.items.map((item) => ({
          ...item,
          materialId: String(item.materialId),
          acceptanceRecordId: String(item.acceptanceRecordId),
          qty: String(item.qty),
          unitPrice: item.unitPrice == null ? '' : String(item.unitPrice)
        }))
      }
      await loadCapacity()
    }
    ready.value = true
  } catch (e) {
    error.value = e instanceof Error ? e.message : '草稿加载失败'
  } finally {
    loading.value = false
  }
}
const scaledQty = (value: string) => {
  if (!/^\d{1,14}(\.\d{1,4})?$/.test(value)) throw new Error('数量最多14位整数和4位小数')
  const [whole, fraction = ''] = value.split('.')
  return BigInt(whole) * 10000n + BigInt(fraction.padEnd(4, '0'))
}
const save = async () => {
  if (saving.value) return
  error.value = ''
  try {
    if (!hasStoredPermission(`project:product-inbound:${sourceId ? 'update' : 'create'}`))
      throw new Error('没有保存权限')
    if (!form.value.projectId || !form.value.inboundDate) throw new Error('请选择项目和入库日期')
    if (!customValid.value) throw new Error('请修正补充字段')
    const sums = new Map<string, bigint>()
    for (const [index, item] of form.value.items.entries()) {
      const capacity = capacities.value.find(
        (batch) => String(batch.acceptanceRecordId) === item.acceptanceRecordId
      )
      if (!capacity || !normalizeLongId(item.materialId))
        throw new Error(`第${index + 1}条明细请选择验收批次和物料`)
      const quantity = scaledQty(item.qty.trim())
      if (quantity <= 0n) throw new Error('入库数量必须大于0')
      sums.set(item.acceptanceRecordId, (sums.get(item.acceptanceRecordId) || 0n) + quantity)
      if (item.unitPrice && !/^\d{1,16}(\.\d{1,2})?$/.test(item.unitPrice))
        throw new Error('单价最多保留2位小数')
    }
    for (const [id, quantity] of sums) {
      const capacity = capacities.value.find((batch) => String(batch.acceptanceRecordId) === id)!
      if (quantity > scaledQty(String(capacity.availableQty)))
        throw new Error(`${capacity.acceptanceNo}合计数量超过可入库数量`)
    }
    saving.value = true
    const payload = {
      ...form.value,
      warehouseCode: 'default',
      warehouseName: '默认仓库',
      id: sourceId || undefined,
      items: form.value.items.map((item) => ({ ...item, unitPrice: item.unitPrice || undefined }))
    }
    if (sourceId) {
      if ((await inboundUpdate(payload)) !== true) throw new Error('保存未成功')
    } else if (!normalizeLongId(await inboundCreate(payload))) throw new Error('创建未返回有效编号')
    showSuccessToast('入库草稿已保存')
    await router.replace('/warehouse/inbounds')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '保存失败，填写内容已保留'
  } finally {
    saving.value = false
  }
}
onMounted(initialize)
</script>
