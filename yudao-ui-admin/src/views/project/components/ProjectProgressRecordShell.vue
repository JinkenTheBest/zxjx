<template>
  <div class="progress-page">
    <section class="progress-hero">
      <div>
        <div class="hero-kicker">PROJECT TIMELINE</div>
        <h1>项目进度记录</h1>
        <p>按项目读取后端进度时间线，展示报工进度、问题处理和下一步计划。</p>
      </div>
      <el-form :inline="true" class="progress-query" @submit.prevent>
        <el-form-item label="项目 ID">
          <el-input
            v-model="projectId"
            placeholder="请输入项目 ID"
            clearable
            class="!w-180px"
            @keyup.enter="loadTimeline"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="loadTimeline">
            <Icon icon="ep:search" class="mr-5px" /> 查询
          </el-button>
        </el-form-item>
      </el-form>
    </section>

    <ContentWrap>
      <el-alert
        v-if="loadError"
        :title="loadError"
        type="error"
        show-icon
        :closable="false"
        class="mb-16px"
      />
      <el-empty v-if="!projectId && !timeline.length" description="请输入项目 ID 后查看时间线" />
      <el-timeline v-else v-loading="loading">
        <el-timeline-item
          v-for="record in timeline"
          :key="record.id"
          :timestamp="formatDateText(record.reportDate || record.createTime)"
          placement="top"
        >
          <article class="timeline-card">
            <div class="timeline-head">
              <strong>进度 {{ formatPercent(record.progressPercent) }}</strong>
              <ProjectStatusTag :value="record.projectStatus" />
            </div>
            <p>{{ record.content || '暂无进度内容' }}</p>
            <dl>
              <div>
                <dt>问题</dt>
                <dd>{{ record.problemDesc || '-' }}</dd>
              </div>
              <div>
                <dt>措施</dt>
                <dd>{{ record.handleMeasure || '-' }}</dd>
              </div>
              <div>
                <dt>计划</dt>
                <dd>{{ record.nextPlan || '-' }}</dd>
              </div>
            </dl>
          </article>
        </el-timeline-item>
      </el-timeline>
      <el-empty v-if="projectId && !loading && !timeline.length && !loadError" description="暂无进度记录" />
    </ContentWrap>
  </div>
</template>

<script lang="ts" setup>
import { ProjectApi } from '@/api/project'
import ProjectStatusTag from './ProjectStatusTag.vue'
import { formatDateText, formatPercent } from './format'

defineOptions({ name: 'ProjectProgressRecordShell' })

const loading = ref(false)
const loadError = ref('')
const projectId = ref('')
const timeline = ref<any[]>([])

const getErrorMessage = (error: unknown) => {
  if (error instanceof Error) return error.message
  if (typeof error === 'string') return error
  return '进度时间线加载失败，请检查项目 ID、权限或后端服务状态'
}

const loadTimeline = async () => {
  if (!projectId.value) {
    loadError.value = '请先输入项目 ID'
    timeline.value = []
    return
  }
  loading.value = true
  loadError.value = ''
  try {
    timeline.value = (await ProjectApi.getProgressTimeline(projectId.value)) || []
  } catch (error) {
    timeline.value = []
    loadError.value = getErrorMessage(error)
  } finally {
    loading.value = false
  }
}
</script>

<style scoped lang="scss">
.progress-hero {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 24px 28px;
  margin-bottom: 16px;
  background: linear-gradient(135deg, #ffffff, #fbf7ef);
  border: 1px solid rgba(199, 162, 101, 0.3);
  border-radius: 8px;
}

.hero-kicker {
  margin-bottom: 8px;
  font-size: 12px;
  font-weight: 800;
  color: #9b7433;
}

.progress-hero h1 {
  margin: 0;
  font-size: 26px;
  color: #172033;
}

.progress-hero p {
  margin: 8px 0 0;
  color: #667085;
}

.progress-query {
  flex: none;
}

.timeline-card {
  padding: 16px;
  background: #fff;
  border: 1px solid rgba(199, 162, 101, 0.22);
  border-radius: 8px;
}

.timeline-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.timeline-card p {
  margin: 10px 0 14px;
  color: #344054;
}

.timeline-card dl {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  margin: 0;
}

.timeline-card dt {
  margin-bottom: 4px;
  color: #9b7433;
  font-weight: 700;
}

.timeline-card dd {
  margin: 0;
  color: #667085;
}

@media (max-width: 900px) {
  .progress-hero {
    align-items: flex-start;
    flex-direction: column;
    gap: 16px;
  }

  .timeline-card dl {
    grid-template-columns: 1fr;
  }
}
</style>
