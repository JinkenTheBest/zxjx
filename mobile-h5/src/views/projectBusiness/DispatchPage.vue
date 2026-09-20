<template>
  <main class="project-business">
    <template v-if="!visible">
    <van-nav-bar title="调度记录" left-arrow @click-left="goBack(router)" />
    <header class="project-overview business-card">
      <div class="project-card-heading">
        <div>
          <span class="project-eyebrow">调度工作台</span>
          <h1>调度记录</h1>
        </div>
        <span class="project-status">业务管理</span>
      </div>
      <p>查看派工、补派与责任变更的完整记录。</p>
    </header>
    <section class="business-card project-search-card">
      <div class="project-card-heading">
        <div>
          <span class="project-eyebrow">筛选条件</span>
          <h2>调度查询</h2>
        </div>
      </div>
      <ProjectSelectField v-model="projectId" @change="search" />
      <TaskSelectField v-model="processTaskId" :project-id="projectId" @change="search" />
      <select v-model="actionType" class="business-select" aria-label="调度动作" @change="search">
        <option value="">全部动作</option>
        <option v-for="(label, key) in actions" :key="key" :value="key">
          {{ label }}
        </option>
      </select>
    </section>
    <div class="business-list-heading">
      <h2>调度记录列表</h2>
      <span>共 {{ total }} 条</span>
    </div>
    <p v-if="error" class="business-error">
      {{ error }}
      <button @click="load">重试</button>
    </p>
    <van-loading v-if="loading" vertical>加载中</van-loading>
    <template v-else>
      <article v-for="row in rows" :key="row.id" class="business-card">
        <div class="project-card-heading">
          <h2>{{ row.projectName || '项目名称暂缺' }}</h2>
          <span class="project-status">{{ actions[row.actionType] || row.actionType }}</span>
        </div>
        <p class="project-code">{{ row.processName || '工序名称暂缺' }}</p>
        <dl class="business-record-facts">
          <div>
            <dt>原负责人</dt>
            <dd>{{ row.fromOwnerUserName || '未分配' }}</dd>
          </div>
          <div>
            <dt>新负责人</dt>
            <dd>{{ row.toOwnerUserName || '未分配' }}</dd>
          </div>
        </dl>
        <p class="project-code">
          {{ row.operatorUserName || '操作人名称暂缺' }} ·
          {{ formatDisplayDateTime(row.operateTime) }}
        </p>
        <div class="business-actions project-card-actions">
          <van-button size="small" type="primary" plain @click="view(row.id)">
            查看调度详情
          </van-button>
        </div>
      </article>
      <van-empty v-if="!rows.length && !error" description="暂无调度记录" />
      <van-pagination
        v-model="pageNo"
        class="business-pagination"
        :total-items="total"
        :items-per-page="10"
        @change="load"
      />
    </template>
    </template>
    <section v-if="visible && detail" class="business-form-page mobile-business-form-page">
      <van-nav-bar title="调度详情" left-arrow left-text="返回列表" @click-left="visible = false" />
      <header class="project-overview business-card">
        <div class="project-card-heading">
          <div><span class="project-eyebrow">调度记录</span><h1>{{ detail.projectName || '调度详情' }}</h1></div>
          <span class="project-status">{{ actions[detail.actionType] || detail.actionType }}</span>
        </div>
        <p>{{ detail.processName || '工序名称暂缺' }}</p>
      </header>
      <section class="business-detail business-form-card">
        <h2>调度信息</h2>
        <dl>
          <template v-for="(value, label) in fields" :key="label">
            <dt>{{ label }}</dt>
            <dd>{{ value ?? '—' }}</dd>
          </template>
        </dl>
      </section>
        <template v-if="detail">
          <section class="business-detail business-form-card">
          <h2>变更前</h2>
          <dl>
            <template
              v-for="entry in getSnapshotEntries(detail.beforeSnapshot, detail, 'before')"
              :key="entry.key"
            >
              <dt>{{ entry.label }}</dt>
              <dd>{{ entry.value }}</dd>
            </template>
          </dl>
          </section>
          <section class="business-detail business-form-card">
          <h2>变更后</h2>
          <dl>
            <template
              v-for="entry in getSnapshotEntries(detail.afterSnapshot, detail, 'after')"
              :key="entry.key"
            >
              <dt>{{ entry.label }}</dt>
              <dd>{{ entry.value }}</dd>
            </template>
          </dl>
          </section>
          <section v-if="Object.keys(detail.customData || {}).length" class="business-detail business-form-card">
          <h2>扩展信息</h2>
          <dl>
            <template v-for="(value, key) in detail.customData" :key="key">
              <dt>{{ key }}</dt>
              <dd>{{ value }}</dd>
            </template>
          </dl>
          </section>
        </template>
      </section>
  </main>
</template>
<script setup lang="ts">
import { goBack } from '@/router/goBack'
import { computed, onMounted, ref, watch, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import {
  ProjectDispatchHistoryApi as api,
  type ProjectDispatchHistoryVO
} from '@/api/mobileProjectBusiness'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import TaskSelectField from './components/TaskSelectField.vue'
import { getSnapshotEntries } from './dispatchDisplay'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import './business.css'
const router = useRouter(),
  rows = ref<ProjectDispatchHistoryVO[]>([]),
  pageNo = ref(1),
  total = ref(0),
  projectId = ref(''),
  processTaskId = ref(''),
  actionType = ref(''),
  loading = ref(false),
  error = ref(''),
  visible = ref(false),
  detail = ref<ProjectDispatchHistoryVO>()
const actions: Record<string, string> = {
  dispatch: '派工',
  supplement: '补派',
  reassign: '改派',
  withdraw: '撤回'
}
async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await api.getDispatchHistoryPage({
      pageNo: pageNo.value,
      pageSize: 10,
      projectId: projectId.value || undefined,
      processTaskId: processTaskId.value || undefined,
      actionType: actionType.value || undefined
    })
    rows.value = data.list
    total.value = data.total
  } catch (e) {
    error.value = e instanceof Error ? e.message : '记录加载失败'
  } finally {
    loading.value = false
  }
}
function search() {
  pageNo.value = 1
  void load()
}
async function view(id: string) {
  try {
    detail.value = await api.getDispatchHistory(id)
    visible.value = true
  } catch (e) {
    error.value = e instanceof Error ? e.message : '详情读取失败'
  }
}
const fields = computed(() => {
  const d = detail.value
  return d
    ? {
        项目: d.projectName,
        工序: d.processName,
        动作: actions[d.actionType] || d.actionType,
        原部门: d.fromOwnerDeptName,
        原负责人: d.fromOwnerUserName,
        新部门: d.toOwnerDeptName,
        新负责人: d.toOwnerUserName,
        交接进度: d.transferProgress,
        调度原因: d.reason,
        操作人: d.operatorUserName,
        操作时间: formatDisplayDateTime(d.operateTime),
        备注: d.remark
      }
    : {}
})
let listScrollTop = 0
watch(visible, async (showDetail) => {
  if (showDetail) listScrollTop = window.scrollY
  await nextTick()
  window.scrollTo({ top: showDetail ? 0 : listScrollTop, behavior: 'instant' })
})
onMounted(load)
</script>
