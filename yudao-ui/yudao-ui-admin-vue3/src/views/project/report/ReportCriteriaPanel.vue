<template>
  <ContentWrap class="report-query-card" :body-style="{ padding: '0' }">
    <el-form v-if="quickFields.length || report?.cutoffDate" class="report-quick-form" label-position="left" label-width="76px" @submit.prevent="$emit('run')">
      <el-form-item v-for="field in quickFields" :key="field.value" :label="field.label" :class="{ 'is-date': field.type === 'date' }">
        <el-date-picker v-if="field.type === 'date'" :model-value="quickValue(field)" type="daterange" value-format="YYYY-MM-DD" range-separator="至" start-placeholder="开始日期" end-placeholder="结束日期" @update:model-value="updateQuickValue(field, $event)" />
        <el-select v-else-if="field.type === 'enum'" :model-value="quickValue(field)" clearable filterable placeholder="全部" @update:model-value="updateQuickValue(field, $event)">
          <el-option v-for="option in enumOptions(field.value)" :key="option" :label="option" :value="option" />
        </el-select>
        <el-input v-else :model-value="quickValue(field)" clearable :placeholder="`搜索${field.label}`" @update:model-value="updateQuickValue(field, $event)" @keyup.enter="$emit('run')" />
      </el-form-item>
      <el-form-item v-if="report?.cutoffDate" label="截止日期">
        <el-date-picker v-model="cutoffDate" type="date" value-format="YYYY-MM-DD" placeholder="选择经营截止日" />
      </el-form-item>
    </el-form>
    <div class="report-filter-toolbar">
      <el-button link type="primary" :aria-expanded="advancedOpen" @click="advancedOpen = !advancedOpen">
        <Icon class="mr-5px" :icon="advancedOpen ? 'ep:arrow-up' : 'ep:arrow-down'" />高级条件<span v-if="filters.length || groupBy.length || sorts.length">（已设置）</span>
      </el-button>
      <div class="report-filter-actions"><slot name="actions"></slot></div>
    </div>
    <el-collapse v-show="advancedOpen" model-value="conditions" class="report-condition-collapse">
      <el-collapse-item name="conditions" title="筛选、分组与排序">
        <el-form class="report-condition-form" label-position="top">
          <el-form-item label="筛选条件">
            <div class="report-rule-list">
              <div v-for="(filter, index) in filters" :key="`filter-${index}`" class="report-rule-row">
                <el-select v-model="filter.fieldCode" class="!w-180px" placeholder="业务字段" @change="filter.value = ''"><el-option v-for="item in fields" :key="item.value" :label="item.label" :value="item.value" /></el-select>
                <el-select v-model="filter.operator" class="!w-130px" placeholder="运算符"><el-option v-for="operator in operatorOptions(filter.fieldCode)" :key="operator.value" :label="operator.label" :value="operator.value" /></el-select>
                <el-date-picker v-if="fieldType(filter.fieldCode) === 'date'" v-model="filter.value" class="!w-260px" :type="filter.operator === 'between' ? 'daterange' : 'date'" value-format="YYYY-MM-DD" range-separator="至" start-placeholder="开始日期" end-placeholder="结束日期" placeholder="选择日期" />
                <el-input-number v-else-if="fieldType(filter.fieldCode) === 'number'" v-model="filter.value" class="!w-220px" :controls="false" placeholder="请输入数值" />
                <el-select v-else-if="fieldType(filter.fieldCode) === 'enum'" v-model="filter.value" class="!w-220px" allow-create clearable filterable placeholder="选择或输入值"><el-option v-for="option in enumOptions(filter.fieldCode)" :key="option" :label="option" :value="option" /></el-select>
                <el-input v-else v-model="filter.value" class="!w-260px" clearable placeholder="请输入筛选值" @keyup.enter="$emit('run')" />
                <el-button link type="danger" @click="filters.splice(index, 1)">移除</el-button>
              </div>
              <el-button plain @click="filters.push({ fieldCode: '', operator: 'contains', value: '' })"><Icon class="mr-5px" icon="ep:plus" />添加筛选</el-button>
            </div>
          </el-form-item>
          <el-form-item label="分组字段"><el-select v-model="groupBy" class="!w-520px" clearable collapse-tags multiple placeholder="不分组（按报表默认粒度分区）"><el-option v-for="item in groupFields" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
          <el-form-item label="排序规则">
            <div class="report-rule-list">
              <div v-for="(sort, index) in sorts" :key="`sort-${index}`" class="report-rule-row">
                <el-select v-model="sort.fieldCode" class="!w-180px" placeholder="业务字段"><el-option v-for="item in fields" :key="item.value" :label="item.label" :value="item.value" /></el-select>
                <el-select v-model="sort.order" class="!w-130px" placeholder="方向"><el-option label="升序" value="asc" /><el-option label="降序" value="desc" /></el-select>
                <el-button link type="danger" @click="sorts.splice(index, 1)">移除</el-button>
              </div>
              <el-button plain @click="sorts.push({ fieldCode: '', order: 'asc' })"><Icon class="mr-5px" icon="ep:plus" />添加排序</el-button>
            </div>
          </el-form-item>
        </el-form>
      </el-collapse-item>
    </el-collapse>
  </ContentWrap>
</template>

<script lang="ts" setup>
import { REPORT_FIELD_CODES } from './reportRequest.mjs'

interface FieldOption { value: string; label: string; type?: string }
interface FilterDraft { fieldCode: string; operator: string; value: any }
interface SortDraft { fieldCode: string; order: 'asc' | 'desc' }

const props = defineProps<{ report?: { name: string; description: string; cutoffDate?: boolean }; fields: FieldOption[]; groupFields: FieldOption[] }>()
defineEmits<{ run: [] }>()
const filters = defineModel<FilterDraft[]>('filters', { required: true })
const groupBy = defineModel<string[]>('groupBy', { required: true })
const sorts = defineModel<SortDraft[]>('sorts', { required: true })
const cutoffDate = defineModel<string>('cutoffDate', { default: '' })
const advancedOpen = ref(false)
const quickFields = computed(() => props.fields.filter((field) =>
  REPORT_FIELD_CODES.includes(field.value) && field.type !== 'number' &&
  !['dimension', 'metric_name', 'warning_reason'].includes(field.value)
).slice(0, 4))
const quickOperator = (field: FieldOption) => field.type === 'date' ? 'between' : field.type === 'enum' ? 'eq' : 'contains'
const quickValue = (field: FieldOption) => filters.value.find((filter) => filter.fieldCode === field.value && filter.operator === quickOperator(field))?.value
const updateQuickValue = (field: FieldOption, value: unknown) => {
  const operator = quickOperator(field)
  const index = filters.value.findIndex((filter) => filter.fieldCode === field.value && filter.operator === operator)
  if (value == null || value === '') {
    if (index >= 0) filters.value.splice(index, 1)
  } else if (index >= 0) {
    filters.value[index].value = value
  } else {
    filters.value.push({ fieldCode: field.value, operator, value })
  }
}

const fieldType = (fieldCode: string) => props.fields.find((item) => item.value === fieldCode)?.type || 'text'
const operatorOptions = (fieldCode: string) => fieldType(fieldCode) === 'text' || fieldType(fieldCode) === 'enum'
  ? [{ label: '等于', value: 'eq' }, { label: '不等于', value: 'ne' }, { label: '包含', value: 'contains' }]
  : [{ label: '等于', value: 'eq' }, { label: '区间', value: 'between' }, { label: '大于', value: 'gt' }, { label: '大于等于', value: 'ge' }, { label: '小于', value: 'lt' }, { label: '小于等于', value: 'le' }]
const enumOptions = (fieldCode: string) => ({
  status: ['待开工', '进行中', '待验收', '返工中', '质保中', '已完成'],
  latest_status: ['待返工', '返工中', '待复验', '已完成'],
  warning_level: ['高', '中', '低'],
  dimension: ['项目', '部门', '人员', '物料', '费用类型', '成本类型', '来源类型']
}[fieldCode] || [])
</script>

<style scoped lang="scss">
.report-condition-form { min-width: 0; }
.report-condition-form :deep(.el-form-item__content) { min-width: 0; }
.report-condition-form :deep(.el-select), .report-condition-form :deep(.el-input), .report-condition-form :deep(.el-input-number), .report-condition-form :deep(.el-date-editor) { max-width: 100% !important; min-width: 0; }
.report-rule-row > :deep(.el-select), .report-rule-row > :deep(.el-input), .report-rule-row > :deep(.el-input-number), .report-rule-row > :deep(.el-date-editor) { flex: 1 1 180px; }
@media (max-width: 600px) { .report-rule-row > :deep(.el-select), .report-rule-row > :deep(.el-input), .report-rule-row > :deep(.el-input-number), .report-rule-row > :deep(.el-date-editor) { flex: none; width: 100% !important; } }
.report-query-card { container-type: inline-size; margin-bottom: 0 !important; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.report-quick-form { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 250px), 1fr)); gap: 14px 20px; padding: 18px 18px 0; }
.report-quick-form :deep(.el-form-item) { min-width: 0; margin: 0; }
.report-quick-form :deep(.el-form-item__label) { color: var(--ui-navy-800); font-size: 12px; }
.report-quick-form :deep(.el-form-item__content), .report-quick-form :deep(.el-date-editor), .report-quick-form :deep(.el-select) { min-width: 0; width: 100%; }
@container (min-width: 560px) { .report-quick-form .is-date { grid-column: span 2; } }
@container (max-width: 559px) { .report-quick-form .is-date { display: block; } }
.report-filter-toolbar { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 12px; padding: 14px 18px; }
.report-filter-actions { display: flex; flex-wrap: wrap; gap: 10px; }
.report-filter-actions :deep(.el-button) { margin: 0; }
.report-condition-collapse { border: 0; border-top: 1px solid var(--ui-border); }
.report-condition-collapse :deep(.el-collapse-item__header) { display: none; }
.report-condition-collapse :deep(.el-collapse-item__wrap) { border-bottom: 0; }
.report-condition-collapse :deep(.el-collapse-item__content) { padding: 16px 18px 0; }
.report-rule-list { display: grid; width: 100%; gap: 8px; } .report-rule-row { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; padding: 10px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-sm); background: var(--ui-canvas); }
@media (max-width: 600px) { .report-rule-row { align-items: stretch; flex-direction: column; } .report-quick-form { grid-template-columns: minmax(0, 1fr); } .report-filter-actions { width: 100%; } }
</style>
