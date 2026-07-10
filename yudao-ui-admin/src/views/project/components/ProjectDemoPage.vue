<template>
  <div class="project-demo-page">
    <section class="project-demo-hero">
      <div class="hero-mark">
        <Icon :icon="icon" :size="26" />
      </div>
      <div class="min-w-0 flex-1">
        <div class="hero-kicker">项目 ERP 审批平台</div>
        <h1>{{ title }}</h1>
        <p>{{ subtitle }}</p>
      </div>
      <div class="hero-metrics">
        <div>
          <span>{{ total }}</span>
          <small>当前记录</small>
        </div>
        <div>
          <span>{{ pendingCount }}</span>
          <small>待处理</small>
        </div>
        <div>
          <span>{{ riskCount }}</span>
          <small>风险项</small>
        </div>
      </div>
    </section>

    <ContentWrap>
      <el-form
        ref="queryFormRef"
        :model="queryParams"
        :inline="true"
        label-width="84px"
        class="-mb-15px"
      >
        <el-form-item
          v-for="field in searchFields"
          :key="field.prop"
          :label="field.label"
          :prop="field.prop"
        >
          <el-select
            v-if="field.type === 'select'"
            v-model="queryParams[field.prop]"
            :placeholder="field.placeholder || `请选择${field.label}`"
            clearable
            class="!w-220px"
          >
            <el-option
              v-for="item in field.options || []"
              :key="String(item.value)"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
          <el-input
            v-else
            v-model="queryParams[field.prop]"
            :placeholder="field.placeholder || `请输入${field.label}`"
            clearable
            class="!w-220px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleQuery">
            <Icon icon="ep:search" class="mr-5px" /> 查询
          </el-button>
          <el-button @click="resetQuery">
            <Icon icon="ep:refresh" class="mr-5px" /> 重置
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <el-alert
        v-if="loadError"
        :title="loadError"
        type="error"
        show-icon
        class="mb-16px"
        :closable="false"
      />
      <el-table
        v-loading="loading"
        :data="list"
        stripe
        border
        :show-overflow-tooltip="true"
        empty-text="暂无数据，演示库可通过导入或 H5 提交流程后查看"
      >
        <el-table-column
          v-for="column in columns"
          :key="column.prop"
          :label="column.label"
          :prop="column.prop"
          :width="column.width"
          :min-width="column.minWidth || 140"
          align="center"
        >
          <template #default="{ row }">
            <ProjectStatusTag
              v-if="column.type === 'status' || column.type === 'risk'"
              :value="row[column.prop]"
            />
            <span v-else>{{ formatCell(row[column.prop], column) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" align="center" fixed="right" width="132">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          </template>
        </el-table-column>
      </el-table>
      <Pagination
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </ContentWrap>

    <el-drawer v-model="detailVisible" :title="`${title}详情`" size="46%">
      <el-descriptions v-if="currentRow" :column="1" border>
        <el-descriptions-item
          v-for="column in columns"
          :key="column.prop"
          :label="column.label"
        >
          <ProjectStatusTag
            v-if="column.type === 'status' || column.type === 'risk'"
            :value="currentRow[column.prop]"
          />
          <span v-else>{{ formatCell(currentRow[column.prop], column) }}</span>
        </el-descriptions-item>
      </el-descriptions>
      <el-divider />
      <el-alert
        v-if="detailError"
        :title="detailError"
        type="warning"
        show-icon
        :closable="false"
        class="mb-16px"
      />
      <div class="detail-note">
        {{ rowHint || '该页面已接入后端管理 API，可作为客户演示的查询与详情入口。' }}
      </div>
    </el-drawer>
  </div>
</template>

<script lang="ts" setup>
import { ProjectApi } from '@/api/project'
import ProjectStatusTag from './ProjectStatusTag.vue'
import { formatCell } from './format'
import type { ProjectColumnConfig, ProjectSearchFieldConfig } from './types'

defineOptions({ name: 'ProjectDemoPage' })

const props = withDefaults(
  defineProps<{
    title: string
    subtitle: string
    icon: string
    endpoint: string
    columns: ProjectColumnConfig[]
    searchFields?: ProjectSearchFieldConfig[]
    rowHint?: string
    detailFromRow?: boolean
  }>(),
  {
    searchFields: () => [],
    rowHint: '',
    detailFromRow: false
  }
)

const loading = ref(false)
const loadError = ref('')
const list = ref<any[]>([])
const total = ref(0)
const detailVisible = ref(false)
const detailError = ref('')
const currentRow = ref<any>()
const queryFormRef = ref()
const queryParams = reactive<Record<string, any>>({
  pageNo: 1,
  pageSize: 10
})

const columns = computed(() => props.columns)
const searchFields = computed(() => props.searchFields)
const title = computed(() => props.title)
const subtitle = computed(() => props.subtitle)
const icon = computed(() => props.icon)
const rowHint = computed(() => props.rowHint)

const pendingCount = computed(
  () =>
    list.value.filter((row) =>
      ['pending', 'submitted', 'approving', 'in_process', 'draft'].includes(
        String(row.approvalStatus || row.status || '').toLowerCase()
      )
    ).length
)
const riskCount = computed(
  () =>
    list.value.filter((row) =>
      ['high', 'medium'].includes(String(row.aiRiskLevel || row.warningLevel || '').toLowerCase())
    ).length
)

const getErrorMessage = (error: unknown) => {
  if (error instanceof Error) return error.message
  if (typeof error === 'string') return error
  return '数据加载失败，请检查登录态、权限或后端服务状态'
}

const getList = async () => {
  loading.value = true
  loadError.value = ''
  try {
    const data = await ProjectApi.getPage(props.endpoint, queryParams)
    list.value = data?.list || []
    total.value = Number(data?.total || 0)
  } catch (error) {
    list.value = []
    total.value = 0
    loadError.value = getErrorMessage(error)
  } finally {
    loading.value = false
  }
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryFormRef.value?.resetFields()
  for (const field of props.searchFields || []) {
    queryParams[field.prop] = undefined
  }
  handleQuery()
}

const openDetail = async (row: any) => {
  currentRow.value = row
  detailError.value = ''
  detailVisible.value = true
  if (props.detailFromRow || !row?.id) return
  try {
    currentRow.value = await ProjectApi.getDetail(props.endpoint, row.id)
  } catch (error) {
    detailError.value = getErrorMessage(error)
    currentRow.value = row
  }
}

onMounted(() => {
  getList()
})
</script>

<style scoped lang="scss">
.project-demo-page {
  --project-gold: #c7a265;
  --project-gold-soft: #f7efe1;
  --project-ink: #172033;
  --project-muted: #667085;
}

.project-demo-hero {
  display: flex;
  gap: 18px;
  align-items: center;
  padding: 22px 24px;
  margin-bottom: 16px;
  overflow: hidden;
  color: var(--project-ink);
  background:
    linear-gradient(135deg, rgba(255, 255, 255, 0.96), rgba(250, 246, 238, 0.98)),
    linear-gradient(90deg, rgba(199, 162, 101, 0.18), rgba(255, 255, 255, 0));
  border: 1px solid rgba(199, 162, 101, 0.28);
  border-radius: 8px;
  box-shadow: 0 16px 40px rgba(23, 32, 51, 0.06);
}

.hero-mark {
  display: flex;
  flex: none;
  align-items: center;
  justify-content: center;
  width: 54px;
  height: 54px;
  color: #7c5b28;
  background: linear-gradient(135deg, #fff8e8, #e7c98d);
  border: 1px solid rgba(199, 162, 101, 0.48);
  border-radius: 8px;
}

.hero-kicker {
  margin-bottom: 4px;
  font-size: 12px;
  font-weight: 700;
  color: #9b7433;
}

.project-demo-hero h1 {
  margin: 0;
  font-size: 24px;
  font-weight: 800;
  letter-spacing: 0;
}

.project-demo-hero p {
  margin: 6px 0 0;
  color: var(--project-muted);
}

.hero-metrics {
  display: grid;
  grid-template-columns: repeat(3, minmax(78px, 1fr));
  gap: 10px;
  min-width: 280px;
}

.hero-metrics div {
  padding: 12px;
  text-align: center;
  background: rgba(255, 255, 255, 0.76);
  border: 1px solid rgba(199, 162, 101, 0.22);
  border-radius: 8px;
}

.hero-metrics span {
  display: block;
  font-size: 22px;
  font-weight: 800;
  color: #7c5b28;
}

.hero-metrics small {
  display: block;
  margin-top: 2px;
  color: var(--project-muted);
}

.detail-note {
  padding: 14px 16px;
  color: #7c5b28;
  background: var(--project-gold-soft);
  border: 1px solid rgba(199, 162, 101, 0.3);
  border-radius: 8px;
}

@media (max-width: 900px) {
  .project-demo-hero {
    align-items: flex-start;
    flex-direction: column;
  }

  .hero-metrics {
    width: 100%;
    min-width: 0;
  }
}
</style>
