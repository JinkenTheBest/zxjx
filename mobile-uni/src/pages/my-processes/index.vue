<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { getMyProcessPage, startProcess, type MyProcess } from '@/api/production'
import BottomNav from '@/components/BottomNav.vue'
import BusinessPager from '@/components/BusinessPager.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import ProcessProgress from '@/components/ProcessProgress.vue'
import { businessStatusLabel } from '@/domain/businessLabels'
import { canFinishProcess, getReportQuantityIssue } from '@/domain/processReporting'
import { formatDate, formatNumber } from '@/domain/businessDisplay'
import { navigateTo } from '@/platform/navigation'
import { decidePermission } from '@/platform/permissions'

type Section = { category: string; title: string; empty: string; rows: MyProcess[]; page: number; total: number; loading: boolean; error: string; request: number }
const section = (category: string, title: string, empty: string): Section => ({ category, title, empty, rows: [], page: 1, total: 0, loading: true, error: '', request: 0 })
const current = reactive([
  section('unfinished', '正在做', '暂无进行中的工序，可从下方待开始的工作中开始。'),
  section('pending', '待开始', '当前没有待开始的工序。')
])
const finished = reactive(section('finished', '已结束的工作', '暂无已结束的工序。'))
const mode = ref<'current' | 'finished'>('current')
const visibleSections = computed(() => mode.value === 'current' ? current : [finished])
const canReport = computed(() => decidePermission('project:work-report:create') === 'allowed')
const canViewReports = computed(() => decidePermission('project:work-report:query') === 'allowed')
const busyId = ref('')

const load = async (item: Section) => {
  const request = ++item.request
  item.loading = true
  item.error = ''
  try {
    const result = await getMyProcessPage({ pageNo: item.page, pageSize: 10, category: item.category })
    if (request !== item.request) return
    item.rows = result.list
    item.total = result.total
  } catch (reason) {
    if (request !== item.request) return
    item.rows = []
    item.error = reason instanceof Error ? reason.message : '我的工作读取：加载失败，请重试'
  } finally {
    if (request === item.request) item.loading = false
  }
}
const refresh = () => Promise.all(visibleSections.value.map(load))
const changeMode = (value: 'current' | 'finished') => { mode.value = value; void refresh() }
const changePage = (item: Section, value: number) => { item.page = value; void load(item) }
const projects = (rows: MyProcess[]) => {
  const groups = new Map<string, { id: string; name: string; tasks: MyProcess[] }>()
  for (const task of rows) {
    if (!groups.has(task.projectId)) groups.set(task.projectId, { id: task.projectId, name: task.projectName || '项目名称暂缺', tasks: [] })
    groups.get(task.projectId)!.tasks.push(task)
  }
  return [...groups.values()]
}
const start = async (task: MyProcess) => {
  if (busyId.value) return
  busyId.value = task.id
  try {
    await startProcess(task.id)
    current.forEach((item) => { item.page = 1 })
    await refresh()
    uni.showToast({ title: task.status === 'paused' ? '工序已恢复' : '工序已开始', icon: 'success' })
  } catch (reason) {
    uni.showToast({
      title: reason instanceof Error ? reason.message : '开始工序：操作失败，请重试',
      icon: 'none',
      duration: 2000
    })
  } finally {
    busyId.value = ''
  }
}
onShow(() => { void refresh() })
</script>

<template>
  <view class="business-page work-page secondary-page">
    <PageHeader title="我的工作" eyebrow="现场报工">
      <button v-if="canViewReports" class="history-link" @click="navigateTo('/pages/work-reports/index')">报工记录 ›</button>
    </PageHeader>
    <text class="work-intro">先看手头的工作，再记录本次完成数量。</text>
    <view class="work-tabs">
      <button :class="{ active: mode === 'current' }" @click="changeMode('current')">当前工作</button>
      <button :class="{ active: mode === 'finished' }" @click="changeMode('finished')">已结束</button>
    </view>
    <view v-for="item in visibleSections" :key="item.category" class="work-section">
      <view class="work-section__heading"><text>{{ item.title }}</text><text v-if="!item.loading && !item.error">{{ item.total }} 道工序</text></view>
      <BusinessState v-if="item.loading" type="loading" :title="`正在读取${item.title}的工作`" />
      <BusinessState v-else-if="item.error" type="error" title="工作加载失败" :description="item.error" @click="load(item)" />
      <view v-else-if="!item.rows.length" class="work-empty">{{ item.empty }}</view>
      <template v-else>
        <view v-for="project in projects(item.rows)" :key="project.id" class="work-project">
          <view class="work-project__heading"><text>{{ project.name }}</text><text>我的工序</text></view>
          <view v-for="task in project.tasks" :key="task.id" class="work-task">
            <view class="work-task__heading"><text>{{ task.processName }}</text><text class="business-status">{{ businessStatusLabel(task.status) }}</text></view>
            <ProcessProgress :value="task.progressPercent" />
            <view class="work-task__numbers"><text>已报 {{ formatNumber(task.reportedQty) }} / {{ formatNumber(task.targetQty) }}</text><text>剩余 {{ formatNumber(task.remainingQty) }}</text></view>
            <text class="work-task__date">计划完成 {{ formatDate(task.planFinishDate) }}</text>
            <text v-if="getReportQuantityIssue(task)" class="form-error">{{ getReportQuantityIssue(task) }}</text>
            <view class="work-task__actions">
              <button class="task-detail" @click="navigateTo(`/pages/my-processes/detail?id=${task.id}`)">工序详情 ›</button>
              <button v-if="task.status === 'pending' || task.status === 'paused'" class="task-primary" :disabled="!!busyId" :loading="busyId === task.id" @click="start(task)">{{ task.status === 'paused' ? '恢复工序' : '开始工序' }}</button>
              <button v-else-if="canFinishProcess(task)" class="task-primary" @click="navigateTo(`/pages/my-processes/detail?id=${task.id}&action=finish`)">完成工序</button>
              <button v-else-if="task.status === 'in_progress' && canReport && !getReportQuantityIssue(task)" class="task-primary" @click="navigateTo(`/pages/work-reports/form?taskId=${task.id}`)">报工</button>
            </view>
          </view>
        </view>
        <BusinessPager :page="item.page" :page-size="10" :total="item.total" @update:page="changePage(item, $event)" />
      </template>
    </view>
    <BottomNav active="reports" />
  </view>
</template>

<style scoped>
.work-page{padding-bottom:calc(170rpx + env(safe-area-inset-bottom))}
.history-link{flex-shrink:0;margin:0 0 0 auto;padding:12rpx 0 12rpx 18rpx;border:0;background:transparent;color:var(--zx-color-primary-dark);font-size:23rpx;line-height:1.5}
.work-intro{display:block;margin:0 0 26rpx;color:var(--zx-color-muted);font-size:23rpx;line-height:1.6}
.work-tabs{display:flex;gap:30rpx;margin-bottom:32rpx;border-bottom:1rpx solid var(--zx-color-border)}
.work-tabs button{margin:0;padding:16rpx 4rpx;border:0;border-bottom:4rpx solid transparent;border-radius:0;background:transparent;color:var(--zx-color-muted);font-size:25rpx;line-height:1.5}
.work-tabs .active{border-bottom-color:var(--zx-color-primary);color:var(--zx-color-primary-dark);font-weight:700}
.work-section + .work-section{margin-top:38rpx}
.work-section__heading{display:flex;align-items:center;justify-content:space-between;margin-bottom:18rpx;gap:16rpx;font-size:28rpx;font-weight:700;color:var(--zx-color-title)}
.work-section__heading>text:last-child{font-size:21rpx;font-weight:400;color:var(--zx-color-muted)}
.work-empty{padding:24rpx 0;color:var(--zx-color-muted);font-size:23rpx;line-height:1.7}
.work-project{overflow:hidden;margin-bottom:22rpx;border:1rpx solid var(--zx-color-border);border-radius:20rpx;background:#fff}
.work-project__heading{display:flex;align-items:baseline;justify-content:space-between;gap:18rpx;padding:22rpx 26rpx;background:var(--zx-color-primary-soft);color:var(--zx-color-primary-dark);font-size:29rpx;font-weight:700;overflow-wrap:anywhere}
.work-project__heading>text:last-child{flex-shrink:0;font-size:20rpx;font-weight:400}
.work-task{padding:24rpx 26rpx}
.work-task + .work-task{border-top:1rpx solid var(--zx-color-border)}
.work-task__heading,.work-task__numbers,.work-task__actions{display:flex;align-items:center;justify-content:space-between;gap:14rpx}
.work-task__heading>text:first-child{min-width:0;color:var(--zx-color-title);font-size:27rpx;font-weight:600;overflow-wrap:anywhere}
.work-task__numbers{flex-wrap:wrap;margin-top:22rpx;color:var(--zx-color-muted);font-size:23rpx}
.work-task__date{display:block;margin-top:14rpx;color:var(--zx-color-muted);font-size:21rpx}
.work-task__actions{margin-top:24rpx}
.work-task__actions button{height:auto;margin:0;border:0;font-size:24rpx;line-height:1.5}
.task-detail{padding:12rpx 0;background:transparent;color:var(--zx-color-muted)}
.work-task__actions .task-primary{min-width:150rpx;padding:15rpx 24rpx;border-radius:12rpx;background:var(--zx-color-primary);color:#fff}
.work-task__actions button[disabled]{opacity:.55}
</style>
