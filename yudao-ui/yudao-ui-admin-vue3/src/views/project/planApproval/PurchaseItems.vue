<template>
  <section class="purchase-items">
    <header><h3>采购物料明细</h3><el-button v-if="!readonly" plain type="primary" @click="addProject">新增项目</el-button></header>
    <p v-if="!readonly">按项目添加采购物料，单价自动带出档案价格，项目金额按单价 × 数量汇总。</p>
    <el-empty v-if="!groups.length" description="请添加采购项目" :image-size="60" />
    <section v-for="group in groups" :key="group.key" class="purchase-group">
      <header class="purchase-group__header">
        <div class="purchase-group__project"><strong>项目</strong><span v-if="readonly">{{ group.projectName || '项目名称不可用' }}</span><ProjectSelect v-else :model-value="group.projectId" @update:model-value="setProject(group.indexes, $event)" /></div>
        <strong class="purchase-group__amount">采购金额 {{ purchaseAmount(group.items) }} 元</strong>
        <el-button v-if="!readonly" link type="danger" @click="remove(group.indexes)">删除项目</el-button>
      </header>
      <el-table :data="group.rows" border>
        <el-table-column type="index" label="#" width="48" />
        <el-table-column label="物料" min-width="190"><template #default="{ row }"><span v-if="readonly">{{ row.item.materialName || '名称不可用' }}</span><MaterialSelect v-else :model-value="String(row.item.materialId || '')" @update:model-value="setMaterial(row.index, $event)" @change="fillPrice(row.index, $event)" /></template></el-table-column>
        <el-table-column label="采购数量" min-width="125"><template #default="{ row }"><span v-if="readonly">{{ formatDecimalDisplay(row.item.qty) }} {{ row.item.unit }}</span><el-input v-else :model-value="row.item.qty" inputmode="decimal" maxlength="19" placeholder="数量" @update:model-value="update(row.index, 'qty', $event)" /></template></el-table-column>
        <el-table-column label="单价（元）" min-width="130"><template #default="{ row }"><span v-if="readonly">{{ formatDecimalDisplay(row.item.unitPrice) }}</span><el-input v-else :model-value="row.item.unitPrice" inputmode="decimal" maxlength="19" placeholder="单价" @update:model-value="update(row.index, 'unitPrice', $event)" /></template></el-table-column>
        <el-table-column label="金额（元）" min-width="115"><template #default="{ row }">{{ lineAmount(row.item) }}</template></el-table-column>
        <el-table-column v-if="!readonly" label="操作" width="70"><template #default="{ row }"><el-button link type="danger" @click="remove([row.index])">删除</el-button></template></el-table-column>
      </el-table>
      <el-button v-if="!readonly" class="purchase-group__add" plain :disabled="!group.projectId" @click="addMaterial(group.projectId)">新增物料</el-button>
    </section>
    <footer>采购总金额 <strong>{{ purchaseAmount(modelValue) }} 元</strong></footer>
  </section>
</template>
<script setup lang="ts">
import { computed, toRaw } from 'vue'
import type { ProjectPlanPurchaseItem } from '@/api/project/planApproval'
import type { ProjectMaterialVO } from '@/api/project/material'
import MaterialSelect from '@/components/MaterialSelect/index.vue'
import ProjectSelect from '@/components/ProjectSelect/index.vue'
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { purchaseAmount, purchaseLineCents, formatPurchaseCents } from './purchaseItems'
const props = withDefaults(defineProps<{ modelValue: ProjectPlanPurchaseItem[]; readonly?: boolean; projectId?: string; projectName?: string }>(), { readonly: false })
const emit = defineEmits<{ 'update:modelValue': [items: ProjectPlanPurchaseItem[]] }>()
let emptyGroupSequence = 0
type DraftItem = ProjectPlanPurchaseItem & { _groupKey?: string }
const groups = computed(() => {
  const grouped = new Map<string, { key: string; projectId: string; projectName?: string; indexes: number[]; items: ProjectPlanPurchaseItem[]; rows: { item: ProjectPlanPurchaseItem; index: number }[] }>()
  props.modelValue.forEach((item, index) => {
    const projectId = String(item.projectId || props.projectId || '')
    const key = projectId || (item as DraftItem)._groupKey || `empty-${index}`
    if (!grouped.has(key)) grouped.set(key, { key, projectId, projectName: item.projectName || props.projectName, indexes: [], items: [], rows: [] })
    const group = grouped.get(key)!
    group.indexes.push(index); group.items.push(item); group.rows.push({ item, index })
  })
  return [...grouped.values()]
})
const lineAmount = (item: ProjectPlanPurchaseItem) => {
  const cents = purchaseLineCents(item)
  return cents === undefined ? '—' : formatPurchaseCents(cents)
}
const addProject = () => addMaterial('')
const addMaterial = (projectId: string) => emit('update:modelValue', [...props.modelValue, { projectId, materialId: '', qty: '', unitPrice: '' }])
const remove = (indexes: number[]) => emit('update:modelValue', props.modelValue.filter((_, index) => !indexes.includes(index)))
const setProject = (indexes: number[], projectId?: string) => {
  const emptyKey = `group-${++emptyGroupSequence}`
  emit('update:modelValue', props.modelValue.map((item, index) => indexes.includes(index) ? { ...item, projectId: projectId || '', projectName: undefined, _groupKey: emptyKey } : item))
}
const update = (index: number, key: 'qty' | 'unitPrice', value: string) => emit('update:modelValue', props.modelValue.map((item, i) => i === index ? { ...item, [key]: value } : item))
const pendingPrices = new WeakSet<ProjectPlanPurchaseItem>()
const setMaterial = (index: number, value: string) => {
  const items = props.modelValue.map((item, i) => {
    if (i !== index) return item
    const next = { ...item, materialId: value, unitPrice: '' }
    pendingPrices.add(next)
    return next
  })
  emit('update:modelValue', items)
}
const fillPrice = (index: number, material?: ProjectMaterialVO) => {
  const row = props.modelValue[index]
  if (!row || !pendingPrices.has(toRaw(row)) || String(material?.id || '') !== String(row.materialId || '')) return
  pendingPrices.delete(toRaw(row))
  update(index, 'unitPrice', String(material?.referencePrice ?? ''))
}
</script>
<style scoped>
.purchase-items { margin-bottom: 20px; }
header { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 12px; }
h3 { margin: 0; color: var(--ui-navy-950); }
p { font-size: 13px; color: var(--ui-text-secondary); }
.purchase-group { margin: 16px 0; padding: 14px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.purchase-group__header { flex-wrap: wrap; }
.purchase-group__project { display: flex; align-items: center; gap: 10px; flex: 1; min-width: 200px; }
.purchase-group__project :deep(.el-select) { flex: 1; min-width: 160px; }
.purchase-group__amount { color: var(--ui-gold-700); font-size: 13px; }
.purchase-group__add { margin-top: 12px; }
footer { text-align: right; color: var(--ui-text-secondary); }
footer strong { color: var(--ui-navy-950); margin-left: 12px; }
</style>
