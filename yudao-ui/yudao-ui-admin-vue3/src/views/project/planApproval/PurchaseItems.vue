<template>
  <section class="purchase-items">
    <header><h3>采购物料明细</h3><el-button v-if="!readonly" plain type="primary" @click="addProject">新增分组</el-button></header>
    <p v-if="!readonly">{{ newManualMaterial ? '选择项目或公司归属后填写物料名称、规格型号、单位和数量，金额待采购定价。' : '选择项目或公司归属添加物料，申请阶段不填写单价，金额待采购定价。' }}</p>
    <el-empty v-if="!groups.length" description="请添加采购分组" :image-size="60" />
    <section v-for="group in groups" :key="group.key" class="purchase-group">
      <header class="purchase-group__header">
        <div class="purchase-group__project">
          <span v-if="readonly" class="purchase-name" :title="group.projectName">{{ group.label }}</span>
          <template v-else>
            <el-select class="purchase-owner" :model-value="group.ownerType" placeholder="选择归属" @update:model-value="setOwner(group.indexes, $event)"><el-option label="项目采购" value="PROJECT" /><el-option label="公司采购" value="COMPANY" /></el-select>
            <ProjectSelect v-if="group.ownerType === 'PROJECT'" :model-value="group.projectId" @update:model-value="setProject(group.indexes, $event)" />
          </template>
        </div>
        <strong class="purchase-group__amount">采购金额 {{ purchaseAmount(group.items) }}{{ purchaseAmount(group.items) === '待采购定价' ? '' : ' 元' }}</strong>
        <el-button v-if="!readonly" link type="danger" @click="remove(group.indexes)">删除分组</el-button>
      </header>
      <el-table :data="group.rows" border>
        <el-table-column type="index" label="#" width="48" />
        <el-table-column label="物料" min-width="190">
          <template #default="{ row }">
            <el-input v-if="canEditManualMaterial(row.item)" :model-value="row.item.materialName" :disabled="disabled" maxlength="200" placeholder="请输入物料名称" @update:model-value="update(row.index, 'materialName', $event)" />
            <span v-else-if="readonly" class="purchase-name" :title="row.item.materialName">{{ row.item.materialName || '名称不可用' }}</span>
            <MaterialSelect v-else :model-value="String(row.item.materialId || '')" @update:model-value="setMaterial(row.index, $event)" @change="fillPrice(row.index, $event)" />
          </template>
        </el-table-column>
        <el-table-column prop="item.specModel" label="规格型号" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">
            <el-input v-if="canEditManualMaterial(row.item)" :model-value="row.item.specModel" :disabled="disabled" maxlength="200" placeholder="请输入规格型号" @update:model-value="update(row.index, 'specModel', $event)" />
            <span v-else>{{ row.item.specModel || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="hasManualMaterial" label="单位" min-width="100">
          <template #default="{ row }">
            <el-input v-if="canEditManualMaterial(row.item)" :model-value="row.item.unit" :disabled="disabled" maxlength="32" placeholder="请输入单位" @update:model-value="update(row.index, 'unit', $event)" />
            <span v-else>{{ row.item.unit || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="采购数量" min-width="125"><template #default="{ row }"><span v-if="readonly">{{ formatDecimalDisplay(row.item.qty) }} {{ hasManualMaterial ? '' : row.item.unit }}</span><el-input v-else :model-value="row.item.qty" inputmode="numeric" maxlength="14" placeholder="正整数数量" @update:model-value="update(row.index, 'qty', $event)"><template #suffix><span v-if="!hasManualMaterial && row.item.unit" class="purchase-unit" :title="row.item.unit">{{ row.item.unit }}</span></template></el-input></template></el-table-column>
        <el-table-column v-if="readonly" label="单价（元）" min-width="130"><template #default="{ row }"><el-input v-if="pricing" :model-value="row.item.unitPrice" :disabled="disabled" inputmode="decimal" placeholder="正单价，最多八位" @update:model-value="update(row.index, 'unitPrice', $event)" /><span v-else>{{ row.item.unitPrice == null || row.item.unitPrice === '' ? '待采购定价' : row.item.unitPrice }}</span></template></el-table-column>
        <el-table-column label="金额（元）" min-width="115"><template #default="{ row }">{{ formatPurchaseLineAmount(row.item) }}</template></el-table-column>
        <el-table-column v-if="!readonly" label="操作" width="70"><template #default="{ row }"><el-button link type="danger" @click="remove([row.index])">删除</el-button></template></el-table-column>
      </el-table>
      <el-button v-if="!readonly" class="purchase-group__add" plain :disabled="!group.ownerType || (group.ownerType === 'PROJECT' && !group.projectId)" @click="addMaterial(group.ownerType, group.projectId)">新增物料</el-button>
    </section>
    <footer>采购总金额 <strong>{{ purchaseAmount(modelValue) }}{{ purchaseAmount(modelValue) === '待采购定价' ? '' : ' 元' }}</strong></footer>
  </section>
</template>
<script setup lang="ts">
import { computed, toRaw } from 'vue'
import type { ProjectPlanPurchaseItem } from '@/api/project/planApproval'
import type { ProjectMaterialVO } from '@/api/project/material'
import MaterialSelect from '@/components/MaterialSelect/index.vue'
import ProjectSelect from '@/components/ProjectSelect/index.vue'
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { formatPurchaseLineAmount, groupPurchaseItems, purchaseAmount } from './purchaseItems'
const props = withDefaults(defineProps<{ modelValue: ProjectPlanPurchaseItem[]; readonly?: boolean; pricing?: boolean; disabled?: boolean; newManualMaterial?: boolean; projectId?: string; projectName?: string }>(), { readonly: false })
const emit = defineEmits<{ 'update:modelValue': [items: ProjectPlanPurchaseItem[]] }>()
const hasManualMaterial = computed(() => props.modelValue.some(item => item.manualMaterial === true))
const canEditManualMaterial = (item: ProjectPlanPurchaseItem) => item.manualMaterial === true && (!props.readonly || props.pricing)
let emptyGroupSequence = 0
const groups = computed(() => groupPurchaseItems(props.modelValue))
const addProject = () => addMaterial()
const addMaterial = (ownerType?: 'PROJECT' | 'COMPANY', projectId?: string) => emit('update:modelValue', [...props.modelValue, { ownerType, projectId: ownerType === 'PROJECT' ? projectId : undefined, manualMaterial: props.newManualMaterial, qty: '' }])
const setOwner = (indexes: number[], ownerType: 'PROJECT' | 'COMPANY') => {
  const emptyKey = `group-${++emptyGroupSequence}`
  emit('update:modelValue', props.modelValue.map((item, index) => indexes.includes(index) ? { ...item, ownerType, projectId: undefined, projectName: undefined, _groupKey: emptyKey } : item))
}
const remove = (indexes: number[]) => emit('update:modelValue', props.modelValue.filter((_, index) => !indexes.includes(index)))
const setProject = (indexes: number[], projectId?: string) => {
  const emptyKey = `group-${++emptyGroupSequence}`
  emit('update:modelValue', props.modelValue.map((item, index) => indexes.includes(index) ? { ...item, projectId: projectId || '', projectName: undefined, _groupKey: emptyKey } : item))
}
const update = (index: number, key: 'qty' | 'unitPrice' | 'materialName' | 'specModel' | 'unit', value: string) => emit('update:modelValue', props.modelValue.map((item, i) => i === index ? { ...item, [key]: value } : item))
const pendingPrices = new WeakSet<ProjectPlanPurchaseItem>()
const setMaterial = (index: number, value: string) => {
  const items = props.modelValue.map((item, i) => {
    if (i !== index) return item
    const next = { ...item, materialId: value, materialName: undefined, specModel: undefined, unit: undefined, unitPrice: undefined }
    pendingPrices.add(next)
    return next
  })
  emit('update:modelValue', items)
}
const fillPrice = (index: number, material?: ProjectMaterialVO) => {
  const row = props.modelValue[index]
  if (!row || !pendingPrices.has(toRaw(row)) || String(material?.id || '') !== String(row.materialId || '')) return
  pendingPrices.delete(toRaw(row))
  emit('update:modelValue', props.modelValue.map((item, i) => i === index ? { ...item, materialName: material?.materialName, specModel: material?.specModel, unit: material?.unit, unitPrice: undefined } : item))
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
.purchase-unit { display: inline-block; max-width: 4em; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 12px; color: var(--ui-text-secondary); }
.purchase-name { display: block; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.purchase-group__project :deep(.purchase-owner) { flex: 0 0 130px; min-width: 130px; }
footer { text-align: right; color: var(--ui-text-secondary); }
footer strong { color: var(--ui-navy-950); margin-left: 12px; }
</style>
