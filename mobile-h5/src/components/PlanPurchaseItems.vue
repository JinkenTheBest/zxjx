<template>
  <section class="purchase-items">
    <h3>采购物料明细</h3>
    <p v-if="!readonly">按项目添加物料，单价自动带出档案价格，项目金额按数量 × 单价汇总。</p>
    <article v-for="group in groups" :key="group.key" class="project-group">
      <strong v-if="readonly">{{ group.items[0].item.projectName || '项目名称未返回' }}</strong>
      <ProjectSelectField v-else :model-value="group.key" required @update:model-value="selectProject(group.key, $event)" />
      <p class="project-total">项目采购金额：{{ purchaseAmount(group.items.map(row => row.item)) }} 元</p>
      <section v-for="row in group.items" :key="row.index" class="material-row">
        <template v-if="readonly">
          <strong>{{ row.item.materialName || '物料名称未返回' }}</strong>
          <p>数量 {{ row.item.qty }} {{ row.item.unit || '' }} · 单价 {{ row.item.unitPrice }} 元</p>
        </template>
        <template v-else>
          <MaterialSelectField :model-value="String(row.item.materialId || '')" required @select="selectMaterial(row.index, $event)" />
          <van-field :model-value="String(row.item.qty ?? '')" label="采购数量" inputmode="decimal" required @update:model-value="update(row.index, 'qty', $event)" />
          <van-field :model-value="String(row.item.unitPrice ?? '')" label="采购单价" inputmode="decimal" required @update:model-value="update(row.index, 'unitPrice', $event)" />
          <van-button native-type="button" size="small" type="danger" plain @click="remove(row.index)">删除物料</van-button>
        </template>
        <p>金额 {{ purchaseAmount([row.item]) }} 元</p>
      </section>
      <div v-if="!readonly" class="group-actions">
        <van-button native-type="button" size="small" @click="add(group.key)">添加物料</van-button>
        <van-button native-type="button" size="small" type="danger" plain @click="removeProject(group.key)">删除项目</van-button>
      </div>
    </article>
    <van-button v-if="!readonly" native-type="button" size="small" :disabled="groups.some(group => !group.key)" @click="add('')">新增项目</van-button>
    <p class="purchase-total">采购总金额：{{ purchaseAmount(modelValue) }} 元</p>
  </section>
</template>
<script setup lang="ts">
import { computed } from 'vue'
import MaterialSelectField from './MaterialSelectField.vue'
import ProjectSelectField from './ProjectSelectField.vue'
import { purchaseAmount, type PlanPurchaseItem } from '@/api/mobilePlanApproval'
import type { MaterialOption } from '@/api/mobileMaterial'
const props = withDefaults(defineProps<{ modelValue: PlanPurchaseItem[]; readonly?: boolean; projectId?: string; projectName?: string }>(), { readonly: false })
const emit = defineEmits<{ 'update:modelValue': [value: PlanPurchaseItem[]] }>()
const groups = computed(() => {
  const result = new Map<string, { key: string; items: { item: PlanPurchaseItem; index: number }[] }>()
  props.modelValue.forEach((item, index) => {
    const key = String(item.projectId || props.projectId || '')
    if (!result.has(key)) result.set(key, { key, items: [] })
    result.get(key)!.items.push({ item: { ...item, projectName: item.projectName || props.projectName }, index })
  })
  return [...result.values()]
})
const selectProject = (key: string, projectId: string) => {
  emit('update:modelValue', props.modelValue.map(item => String(item.projectId || '') === key ? { ...item, projectId, projectName: undefined } : item))
}
const add = (projectId: string) => emit('update:modelValue', [...props.modelValue, { projectId, materialId: '', qty: '', unitPrice: '' }])
const remove = (index: number) => emit('update:modelValue', props.modelValue.filter((_, row) => row !== index))
const removeProject = (key: string) => emit('update:modelValue', props.modelValue.filter(item => String(item.projectId || '') !== key))
const selectMaterial = (index: number, material: MaterialOption) => {
  emit('update:modelValue', props.modelValue.map((item, row) => row === index ? {
    ...item,
    materialId: String(material.id),
    materialName: material.materialName,
    unitPrice: String(material.referencePrice ?? '')
  } : item))
}
const update = (index: number, field: 'qty' | 'unitPrice', value: string) => {
  emit('update:modelValue', props.modelValue.map((item, row) => row === index ? { ...item, [field]: value } : item))
}
</script>
<style scoped>
.purchase-items { padding: 12px 0; }
.purchase-items h3 { margin: 0 0 10px; }
.purchase-items p { color: var(--ui-text-secondary); font-size: 13px; }
.project-group { padding: 12px; border: 1px solid var(--ui-border); border-radius: 12px; margin-bottom: 12px; }
.material-row { padding: 12px 0; border-top: 1px solid var(--ui-border); }
.group-actions { display: flex; gap: 10px; }
.purchase-items .project-total, .purchase-items .purchase-total { font-weight: 600; color: var(--ui-text-primary); }
</style>
