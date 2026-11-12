<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { getHistoryPage, getProjectOptions, type DispatchHistory, type SimpleOption } from '@/api/projectProcess'
import BusinessPager from '@/components/BusinessPager.vue'
import BusinessPicker, { type PickerOption } from '@/components/BusinessPicker.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { formatDate, formatNumber } from '@/domain/businessDisplay'
import { navigateTo } from '@/platform/navigation'
import { decidePermission } from '@/platform/permissions'

const PAGE_SIZE=10
const rows=ref<DispatchHistory[]>([]),total=ref(0),pageNo=ref(1),projectId=ref(''),actionType=ref(''),projects=ref<SimpleOption[]>([])
const loading=ref(false),error=ref('')
const allowed=computed(()=>decidePermission('project:dispatch-history:query'))
const projectOptions=computed<PickerOption[]>(()=>[{label:'全部项目',value:''},...projects.value.map(item=>({label:item.name,value:item.id}))])
const actions:Record<string,string>={dispatch:'派工',assign:'派工',supplement:'补派',withdraw:'撤回',handover:'交接',reassign:'改派'}
const actionOptions:PickerOption[]=[{label:'全部动作',value:''},...Object.entries(actions).map(([value,label])=>({value,label}))]
const load=async()=>{loading.value=true;error.value='';try{const result=await getHistoryPage({pageNo:pageNo.value,pageSize:PAGE_SIZE,projectId:projectId.value||undefined,actionType:actionType.value||undefined});rows.value=result.list;total.value=result.total}catch(cause){error.value=cause instanceof Error?cause.message:'调度记录列表读取：加载失败'}finally{loading.value=false}}
const open=async(id:string)=>{try{await navigateTo(`/pages/dispatch-history/detail?id=${encodeURIComponent(id)}`)}catch{error.value='调度记录详情页面打开失败，请重试'}}
watch(pageNo,()=>void load())
onMounted(async()=>{if(allowed.value==='allowed'){try{projects.value=await getProjectOptions()}catch(cause){error.value=cause instanceof Error?cause.message:'项目选项读取：加载失败'}await load()}})
</script>

<template><view class="business-page secondary-page"><PageHeader title="调度记录" eyebrow="DISPATCH HISTORY" back /><BusinessState v-if="allowed==='denied'" type="denied" title="无调度记录查看权限" />
  <template v-else><view class="filters"><BusinessPicker v-model="projectId" :options="projectOptions" @update:model-value="pageNo=1;load()" /><BusinessPicker v-model="actionType" :options="actionOptions" @update:model-value="pageNo=1;load()" /></view><BusinessState v-if="loading" type="loading" title="正在读取调度记录" /><BusinessState v-else-if="error" type="error" title="调度记录加载失败" :description="error" @click="load" /><BusinessState v-else-if="!rows.length" type="empty" title="暂无调度记录" /><view class="record-list" v-if="rows.length"><view v-for="item in rows" :key="item.id" class="business-card zx-card"><view class="business-card__head"><view class="business-card__copy"><text class="business-card__title">{{ item.projectName||'项目名称暂缺' }} · {{ item.processName||'工序名称暂缺' }}</text><text class="business-card__sub">{{ item.operatorUserName||'操作人不可用' }} · {{ formatDate(item.operateTime,true) }}</text></view><text class="business-status">{{ actions[item.actionType]||item.actionType }}</text></view><view class="business-grid"><view><text>本次追加工费</text><text>{{ formatNumber(item.additionalLaborAmount) }}</text></view><view><text>工费日期</text><text>{{ formatDate(item.feeDate) }}</text></view><view><text>工费统计月</text><text>{{ item.laborMonth||'—' }}</text></view><view><text>原负责人</text><text>{{ item.fromOwnerUserName||'未分配' }}</text></view><view><text>新负责人</text><text>{{ item.toOwnerUserName||'未分配' }}</text></view><view><text>原部门</text><text>{{ item.fromOwnerDeptName||'未分配' }}</text></view><view><text>新部门</text><text>{{ item.toOwnerDeptName||'未分配' }}</text></view></view><view class="business-actions"><button @click="open(item.id)">详情</button></view></view></view><BusinessPager v-model:page="pageNo" :page-size="PAGE_SIZE" :total="total" /></template>
<view class="empty-gap" /></view></template>

<style scoped>.filters{display:grid;grid-template-columns:1fr 1fr;gap:14rpx;margin:18rpx 0}</style>
