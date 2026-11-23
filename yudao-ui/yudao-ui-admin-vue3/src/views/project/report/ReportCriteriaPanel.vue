<template>
  <ContentWrap class="report-query-card" :body-style="{ padding: '0' }">
    <el-form v-if="projectFilter || quickFields.length || report?.cutoffDate || report?.monthRange" class="report-quick-form" label-position="left" label-width="76px" @submit.prevent="$emit('run')">
      <el-form-item v-if="projectFilter" label="项目"><ProjectSelect v-model="projectId" placeholder="全部项目，可搜索选择" /></el-form-item>
      <el-form-item v-if="report?.monthRange" label="统计月份" class="is-date">
        <el-date-picker v-model="monthRange" type="monthrange" value-format="YYYY-MM" format="YYYY年MM月" range-separator="至" start-placeholder="开始月份" end-placeholder="结束月份" clearable />
      </el-form-item>
      <el-form-item v-for="field in quickFields" :key="field.value" :label="field.label" :class="{ 'is-date': field.type === 'date' }">
        <el-date-picker v-if="field.type === 'date'" :model-value="quickValue(field)" type="daterange" value-format="YYYY-MM-DD" range-separator="至" start-placeholder="开始日期" end-placeholder="结束日期" @update:model-value="updateQuickValue(field, $event)" />
        <el-select v-else-if="searchableFields.includes(field.value)" :model-value="quickValue(field)" clearable filterable :loading="optionsLoading" :placeholder="`请选择或搜索${field.label}`" @visible-change="loadOptions" @update:model-value="updateQuickValue(field, $event)">
          <el-option v-for="option in optionsFor(field.value)" :key="option" :label="option" :value="option" />
          <template #empty>{{ optionsLoading ? '正在加载筛选选项' : optionsError || '没有匹配的选项' }}</template>
          <template v-if="optionsError" #footer><el-button link type="danger" @click="loadOptions(true)">重新加载筛选选项</el-button></template>
        </el-select>
        <el-select v-else-if="businessOptions(field.value).length" :model-value="quickValue(field)" clearable filterable allow-create default-first-option placeholder="全部类型" @update:model-value="updateQuickValue(field, $event)">
          <el-option v-for="option in businessOptions(field.value)" :key="option.value" :label="option.label" :value="option.value" />
        </el-select>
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
                <el-select v-else-if="businessOptions(filter.fieldCode).length" v-model="filter.value" class="!w-220px" clearable filterable allow-create default-first-option placeholder="选择类型">
                  <el-option v-for="option in businessOptions(filter.fieldCode)" :key="option.value" :label="option.label" :value="option.value" />
                </el-select>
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
                <el-select v-model="sort.fieldCode" class="!w-180px" placeholder="业务字段"><el-option v-for="item in sortFields" :key="item.value" :label="item.label" :value="item.value" /></el-select>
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
import ProjectSelect from '@/components/ProjectSelect/index.vue'
import { ProjectReportApi } from '@/api/project/report'
import { buildReportQueryRequest, REPORT_FIELD_CODES } from './reportRequest.mjs'
import { REPORT_CATALOG } from './reportCatalog.mjs'
import { costTypeOptions, costSourceOptions } from '@/views/project/shared/businessDisplay'

interface FieldOption { value: string; label: string; type?: string }
interface FilterDraft { fieldCode: string; operator: string; value: any }
interface SortDraft { fieldCode: string; order: 'asc' | 'desc' }

const props = defineProps<{ report?: { code: string; reportCode: string; name: string; description: string; cutoffDate?: boolean; monthRange?: boolean }; fields: FieldOption[]; groupFields: FieldOption[] }>()
defineEmits<{ run: [] }>()
const filters = defineModel<FilterDraft[]>('filters', { required: true })
const groupBy = defineModel<string[]>('groupBy', { required: true })
const sorts = defineModel<SortDraft[]>('sorts', { required: true })
const cutoffDate = defineModel<string>('cutoffDate', { default: '' })
const monthRange = defineModel<string[]>('monthRange', { default: () => [] })
const searchableFields = ['project_name', 'material_code', 'material_name']
const optionRows = ref<Record<string, unknown>[]>([])
const optionsLoading = ref(false)
const optionsError = ref('')
const optionsLoaded = ref(false)
let optionsSequence = 0
const optionsFor = (field: string) => [...new Set(optionRows.value
  .map(row => row[field])
  .filter((value): value is string => typeof value === 'string' && value.trim().length > 0))]
const loadOptions = async (visible: boolean) => {
  if (!visible || optionsLoading.value || (optionsLoaded.value && !optionsError.value) || !props.report?.reportCode) return
  const sequence = ++optionsSequence
  optionsLoading.value = true
  optionsError.value = ''
  try {
    const data = await ProjectReportApi.queryReport(buildReportQueryRequest({
      reportCode: props.report.reportCode,
      asOfDate: props.report.cutoffDate ? cutoffDate.value : undefined
    }))
    if (sequence !== optionsSequence) return
    optionRows.value = [...(data.rows || []), ...(data.sections || []).flatMap(section => section.rows || [])]
    optionsLoaded.value = true
  } catch (error) {
    if (sequence !== optionsSequence) return
    optionsError.value = '筛选选项加载失败'
    console.error('报表筛选选项加载失败', error)
  } finally {
    if (sequence === optionsSequence) optionsLoading.value = false
  }
}
watch(cutoffDate, () => {
  if (!props.report?.cutoffDate) return
  optionsSequence++
  optionRows.value = []
  optionsLoaded.value = false
  optionsLoading.value = false
  optionsError.value = ''
})
const businessOptions = (field: string) => field === 'cost_type' ? costTypeOptions : field === 'source_type' ? costSourceOptions : []
const sortFields = computed(() => {
  const options = new Map<string, FieldOption>(props.fields.map(field => [field.value, field]))
  const labels = new Map<string, FieldOption>(REPORT_CATALOG.flatMap(report => report.fields).map(field => [field.value, field]))
  const common = [
    { value: 'metric_value', label: props.fields.find(field => field.value === 'amount')?.label || '指标值' },
    { value: 'metric_name', label: '统计指标' }, { value: 'metric_unit', label: '指标单位' },
    { value: 'item_name', label: '业务项目' }, { value: 'biz_date', label: '业务日期' },
    { value: 'report_name', label: '报表名称' }, { value: 'remark', label: '备注' }
  ]
  common.forEach(field => options.set(field.value, field))
  sorts.value.forEach(sort => {
    if (sort.fieldCode && !options.has(sort.fieldCode)) options.set(sort.fieldCode, labels.get(sort.fieldCode) || { value: sort.fieldCode, label: '统计字段' })
  })
  return [...options.values()]
})
const projectId = defineModel<string>('projectId')
const projectFilter = computed(() => ['expense', 'cost-structure'].includes(props.report?.code || ''))
const advancedOpen = ref(false)
const quickFields = computed(() => props.fields.filter((field) =>
  !(projectFilter.value && ['project_code', 'project_name'].includes(field.value)) &&
  REPORT_FIELD_CODES.includes(field.value) && field.type !== 'number' &&
  !['dimension', 'metric_name', 'warning_reason'].includes(field.value)
).slice(0, 4))
const quickOperator = (field: FieldOption) => field.type === 'date' ? 'between' : field.type === 'enum' || searchableFields.includes(field.value) ? 'eq' : 'contains'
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
