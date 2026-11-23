<script setup lang="ts">
import { computed, ref } from 'vue'
import type { ReportFilter, ReportSort } from '@/api/report'
import ReportProjectPicker from './ReportProjectPicker.vue'
import ReportFilterPicker from './ReportFilterPicker.vue'
import BusinessPicker from '@/components/BusinessPicker.vue'
import BusinessDatePicker from '@/components/BusinessDatePicker.vue'
import { eventValue } from '@/domain/businessDisplay'
import { reportGroupFields, type ReportCatalogItem, type ReportField } from '@/domain/reportCatalog'
const props = defineProps<{ report: ReportCatalogItem & { reportCode: string }; filters: ReportFilter[]; groupBy: string[]; sorts: ReportSort[]; asOfDate: string; projectId?: string }>()
const emit = defineEmits<{ (event:'update:projectId',value:string):void; (event:'update:filters', value:ReportFilter[]):void; (event:'update:groupBy',value:string[]):void; (event:'update:sorts',value:ReportSort[]):void; (event:'update:asOfDate',value:string):void }>()
const projectFilter = computed(() => ['expense','cost-structure'].includes(props.report.code))
const advanced = ref(false)
const quickFields = computed(() => props.report.fields.filter(field => !(projectFilter.value && ['project_code','project_name'].includes(field.value)) && field.type !== 'number' && !['dimension','metric_name','warning_reason'].includes(field.value)).slice(0,4))
const fieldOptions = computed(() => props.report.fields.map(field => ({label:field.label,value:field.value})))
const groupFields = computed(() => reportGroupFields(props.report))
const typeOf = (fieldCode:string) => props.report.fields.find(field=>field.value===fieldCode)?.type || 'text'
const operatorOptions = (fieldCode:string) => ['text','enum'].includes(typeOf(fieldCode)) ? [{label:'等于',value:'eq'},{label:'不等于',value:'ne'},{label:'包含',value:'contains'}] : [{label:'等于',value:'eq'},{label:'区间',value:'between'},{label:'大于',value:'gt'},{label:'大于等于',value:'ge'},{label:'小于',value:'lt'},{label:'小于等于',value:'le'}]
const quickOperator = (field:ReportField) => field.type==='date'?'between':field.type==='enum'||['project_name','material_code','material_name'].includes(field.value)?'eq':'contains'
const quickValue = (field:ReportField) => props.filters.find(filter=>filter.fieldCode===field.value&&filter.operator===quickOperator(field))?.value
const rangePart = (value:unknown,index:number) => String((Array.isArray(value)?value:String(value??'').split(','))[index]??'')
const setQuick = (field:ReportField,value:unknown) => {
  const operator=quickOperator(field), filters=props.filters.filter(filter=>filter.fieldCode!==field.value||filter.operator!==operator)
  if(value!==''&&value!=null&&(!Array.isArray(value)||value.some(Boolean))) filters.push({fieldCode:field.value,operator,value})
  emit('update:filters',filters)
}
const setQuickDate = (field:ReportField,index:number,value:string) => { const range=[rangePart(quickValue(field),0),rangePart(quickValue(field),1)];range[index]=value;setQuick(field,range) }
const updateFilter = (index:number,patch:Partial<ReportFilter>) => emit('update:filters',props.filters.map((filter,at)=>at===index?{...filter,...patch}:filter))
const changeField = (index:number,value:string|number) => updateFilter(index,{fieldCode:String(value),operator:['text','enum'].includes(typeOf(String(value)))?'contains':'eq',value:''})
const changeOperator = (index:number,value:string|number) => updateFilter(index,{operator:String(value),value:''})
const setRange = (index:number,part:number,value:string) => { const range=[rangePart(props.filters[index].value,0),rangePart(props.filters[index].value,1)];range[part]=value;updateFilter(index,{value:range}) }
const removeFilter = (index:number) => emit('update:filters',props.filters.filter((_,at)=>at!==index))
const addFilter = () => emit('update:filters',[...props.filters,{fieldCode:'',operator:'contains',value:''}])
const toggleGroup = (value:string) => emit('update:groupBy',props.groupBy.includes(value)?props.groupBy.filter(item=>item!==value):[...props.groupBy,value])
const updateSort = (index:number,patch:Partial<ReportSort>) => emit('update:sorts',props.sorts.map((sort,at)=>at===index?{...sort,...patch}:sort))
</script>
<template>
  <view class="report-criteria">
    <view class="criteria-heading"><text>筛选报表</text><text>{{ report.name }}</text></view>
    <view class="quick-fields">
      <view v-if="projectFilter" class="criteria-field"><text>项目</text><ReportProjectPicker :model-value="projectId" @update:model-value="emit('update:projectId',$event)" /></view>
      <view v-for="field in quickFields" :key="field.value" class="criteria-field"><text>{{ field.label }}</text>
        <view v-if="field.type==='date'" class="range-fields">
          <view class="range-control"><BusinessDatePicker :value="rangePart(quickValue(field),0)" :title="field.label+'开始'" @change="setQuickDate(field,0,$event.detail.value)"><view class="date-field">{{ rangePart(quickValue(field),0)||'开始日期' }}</view></BusinessDatePicker></view>
          <text>至</text>
          <view class="range-control"><BusinessDatePicker :value="rangePart(quickValue(field),1)" :title="field.label+'结束'" @change="setQuickDate(field,1,$event.detail.value)"><view class="date-field">{{ rangePart(quickValue(field),1)||'结束日期' }}</view></BusinessDatePicker></view>
        </view>
        <ReportFilterPicker v-else-if="['project_name','material_code','material_name'].includes(field.value)" :report-code="report.reportCode" :as-of-date="report.cutoffDate ? asOfDate : undefined" :field-code="field.value" :label="field.label" :model-value="String(quickValue(field)??'')" @update:model-value="setQuick(field,$event)" />
        <input v-else :value="String(quickValue(field)??'')" :placeholder="'输入'+field.label" @input="setQuick(field,eventValue($event))" />
      </view>
      <view v-if="report.cutoffDate" class="criteria-field"><text>截止日期</text><BusinessDatePicker :value="asOfDate" title="选择经营截止日" @change="emit('update:asOfDate',$event.detail.value)"><view class="date-field">{{ asOfDate||'选择截止日期' }}</view></BusinessDatePicker></view>
    </view>
    <button class="advanced-toggle" :aria-expanded="advanced" @click="advanced=!advanced">{{ advanced?'收起':'展开' }}高级条件 <text>{{ filters.length||groupBy.length||sorts.length?'· 已设置':'' }}</text><uni-icons class="advanced-toggle__arrow" :type="advanced ? 'top' : 'bottom'" :size="18" color="#226c59" /></button>
    <view v-if="advanced" class="advanced-fields">
      <text class="subheading">筛选条件</text><view v-for="(filter,index) in filters" :key="index" class="rule-row">
        <view class="rule-selects">
          <view class="rule-control"><BusinessPicker :model-value="filter.fieldCode" :options="fieldOptions" title="选择筛选字段" placeholder="业务字段" @update:model-value="changeField(index,$event)" /></view>
          <view class="rule-control"><BusinessPicker :model-value="filter.operator" :options="operatorOptions(filter.fieldCode)" title="选择运算符" @update:model-value="changeOperator(index,$event)" /></view>
        </view>
        <view v-if="filter.operator==='between'" class="range-fields">
          <template v-if="typeOf(filter.fieldCode)==='date'">
            <view class="range-control"><BusinessDatePicker :value="rangePart(filter.value,0)" title="选择开始日期" @change="setRange(index,0,$event.detail.value)"><view class="date-field">{{ rangePart(filter.value,0)||'开始日期' }}</view></BusinessDatePicker></view>
            <text>至</text>
            <view class="range-control"><BusinessDatePicker :value="rangePart(filter.value,1)" title="选择结束日期" @change="setRange(index,1,$event.detail.value)"><view class="date-field">{{ rangePart(filter.value,1)||'结束日期' }}</view></BusinessDatePicker></view>
          </template>
          <template v-else>
            <input class="range-control" :value="rangePart(filter.value,0)" placeholder="起始值" @input="setRange(index,0,eventValue($event))" />
            <text>至</text>
            <input class="range-control" :value="rangePart(filter.value,1)" placeholder="结束值" @input="setRange(index,1,eventValue($event))" />
          </template>
        </view>
        <BusinessDatePicker v-else-if="typeOf(filter.fieldCode)==='date'" :value="String(filter.value??'')" title="选择筛选日期" @change="updateFilter(index,{value:$event.detail.value})"><view class="date-field">{{ filter.value||'选择日期' }}</view></BusinessDatePicker>
        <input v-else :value="String(filter.value??'')" placeholder="输入筛选值" @input="updateFilter(index,{value:eventValue($event)})" />
        <button class="remove" @click="removeFilter(index)">移除条件</button>
      </view><button class="add" @click="addFilter">＋ 添加筛选</button>
      <text class="subheading">分组字段</text><view class="group-options"><button v-for="field in groupFields" :key="field.value" :class="{selected:groupBy.includes(field.value)}" :aria-pressed="groupBy.includes(field.value)" @click="toggleGroup(field.value)">{{ field.label }} {{ groupBy.includes(field.value)?'✓':'' }}</button></view><text class="hint">不选分组时，保留报表默认的统计分区</text>
      <text class="subheading">排序规则</text><view v-for="(sort,index) in sorts" :key="index" class="rule-row">
        <view class="rule-selects">
          <view class="rule-control"><BusinessPicker :model-value="sort.fieldCode" :options="fieldOptions" title="选择排序字段" @update:model-value="updateSort(index,{fieldCode:String($event)})" /></view>
          <view class="rule-control"><BusinessPicker :model-value="sort.order" :options="[{label:'升序',value:'asc'},{label:'降序',value:'desc'}]" title="选择排序方向" @update:model-value="updateSort(index,{order:$event==='desc'?'desc':'asc'})" /></view>
        </view>
        <button class="remove" @click="emit('update:sorts',sorts.filter((_,at)=>at!==index))">移除排序</button>
      </view><button class="add" @click="emit('update:sorts',[...sorts,{fieldCode:'',order:'asc'}])">＋ 添加排序</button>
    </view>
  </view>
</template>
<style scoped>
.report-criteria{padding:28rpx;background:#fff;border-radius:22rpx}.criteria-heading{display:flex;align-items:baseline;justify-content:space-between;gap:18rpx;margin-bottom:24rpx;font-size:30rpx;font-weight:600}.criteria-heading>text+text{font-size:23rpx;color:var(--zx-color-muted);font-weight:400}.quick-fields{display:grid;gap:24rpx}.criteria-field>text{display:block;margin-bottom:10rpx;color:var(--zx-color-muted);font-size:24rpx}input,.date-field{box-sizing:border-box;min-width:0;width:100%;height:82rpx;padding:0 20rpx;border-radius:14rpx;border:1rpx solid var(--zx-color-border);background:#fff;color:var(--zx-color-title);font-size:25rpx;line-height:82rpx}.date-field{overflow:hidden;white-space:nowrap;text-overflow:ellipsis}.range-fields{display:grid;grid-template-columns:minmax(0,1fr) auto minmax(0,1fr);min-width:0;align-items:center;gap:14rpx}.range-control{min-width:0}.range-fields>text{color:var(--zx-color-muted);font-size:23rpx}.advanced-toggle{display:flex;min-height:88rpx;align-items:center;gap:8rpx;width:100%;margin:26rpx 0 0;padding:24rpx 0 0;border-top:1rpx solid var(--zx-color-border);border-radius:0;background:transparent;color:var(--zx-color-primary-dark);font-size:25rpx;text-align:left;line-height:1.6}.advanced-toggle__arrow{margin-left:auto;flex-shrink:0}.advanced-fields{margin-top:28rpx}.subheading{display:block;margin:28rpx 0 18rpx;font-size:26rpx;font-weight:600}.rule-row{margin-bottom:20rpx;padding:20rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx}.rule-selects{display:flex;gap:14rpx;margin-bottom:16rpx}.rule-control{min-width:0;flex:1}.remove,.add{margin:10rpx 0 0;padding:0 4rpx;background:transparent;color:var(--zx-color-primary-dark);font-size:24rpx;line-height:60rpx}.remove{color:var(--zx-color-danger);text-align:right}.group-options{display:flex;gap:14rpx;flex-wrap:wrap}.group-options button{margin:0;padding:0 20rpx;border-radius:12rpx;background:#f1f3ef;color:var(--zx-color-muted);font-size:24rpx;line-height:64rpx}.group-options .selected{background:var(--zx-color-primary-soft);color:var(--zx-color-primary-dark)}.hint{display:block;margin-top:16rpx;color:var(--zx-color-muted);font-size:23rpx;line-height:1.6}button::after{border:0}
</style>
