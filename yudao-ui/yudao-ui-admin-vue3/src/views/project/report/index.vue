<template>
  <div class="report-page">
    <header class="report-page-heading">
      <h1>{{ reportScope === 'company' ? '公司成本统计' : selectedReportName || '项目经营报表' }}</h1>
      <p>{{ reportScope === 'company' ? '独立查看公司支出，不计入项目成本和项目利润。' : reportResult?.description || selectedReport?.description || '先选报表，再查看汇总、分类与明细。' }}</p>
    </header>
    <nav class="report-scope" aria-label="核算范围"><button :class="{ active: reportScope === 'project' }" @click="reportScope = 'project'"><strong>项目经营</strong><span>项目成本、回款与利润</span></button><button v-if="checkPermi(['project:company-cost:query'])" :class="{ active: reportScope === 'company' }" @click="reportScope = 'company'"><strong>公司成本</strong><span>独立支出分类与明细</span></button></nav><CompanyCostOverview v-if="reportScope === 'company'" /><div v-else class="report-layout">
      <ReportDirectory :model-value="selectedReportCode" :groups="reportGroups" :loading="definitionsLoading" :error-message="definitionErrorMessage" @update:model-value="selectReport" @reload="loadDefinitions" />
      <main class="report-workspace">
        <section v-if="!selectedReportCode && !definitionsLoading" class="report-workspace__empty">
          <Icon icon="ep:data-analysis" :size="34" />
          <strong>请选择报表</strong>
        </section>
        <template v-if="selectedReportCode">
          <ReportSummaryCards :cards="reportResult?.summaryCards" :loading="queryLoading" :report-code="reportResult?.reportCode || selectedReportCode" />
          <ReportCriteriaPanel :key="selectedReportCode" v-model:project-id="projectId" v-model:filters="filterDrafts" v-model:group-by="groupBy" v-model:sorts="sortDrafts" v-model:cutoff-date="asOfDate" v-model:month-range="monthRange" :report="selectedReport" :fields="selectedReport?.fields || []" :group-fields="groupFieldOptions" @run="runReportQuery">
            <template #actions>
              <el-button :disabled="definitionsLoading" :loading="queryLoading" class="report-query-button" type="warning" @click="runReportQuery">
                <Icon class="mr-5px" icon="ep:search" />查询
              </el-button>
              <el-button v-hasPermi="['project:report:export']" :disabled="definitionsLoading" :loading="exportLoading" type="primary" @click="handleExport">
                <Icon class="mr-5px" icon="ep:download" />按当前条件导出
              </el-button>
              <el-button :disabled="definitionsLoading || queryLoading" @click="runReportQuery">
                <Icon class="mr-5px" icon="ep:refresh" />刷新
              </el-button>
            </template>
          </ReportCriteriaPanel>
          <ReportResultPanel :result="reportResult" :report-code="selectedReportCode" :report-name="selectedReportName" :description="selectedReport?.description" :loading="queryLoading" :error-message="queryErrorMessage" :export-error-message="exportErrorMessage" @retry="runReportQuery" />
        </template>
      </main>
    </div>
  </div>
</template>

<style lang="scss" scoped>
.report-page { min-width: 0; padding: 0 0 20px; color: var(--ui-text); }
.report-page-heading { display: flex; align-items: center; gap: 18px; min-height: 46px; margin-bottom: 12px; }
.report-page-heading h1 { flex-shrink: 0; margin: 0; color: var(--ui-navy-950); font-size: 22px; font-weight: 700; line-height: 1.4; }
.report-page-heading p { margin: 0; padding-left: 18px; border-left: 1px solid var(--ui-border); color: var(--ui-text-secondary); font-size: 12px; }
.report-layout { display: grid; grid-template-columns: 220px minmax(0, 1fr); align-items: start; gap: 14px; }
.report-workspace { display: grid; min-width: 0; gap: 12px; }
.report-workspace__empty { display: flex; min-height: 280px; align-items: center; justify-content: center; flex-direction: column; gap: 12px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); color: var(--ui-text-secondary); background: var(--ui-surface); }
.report-query-button { --el-button-bg-color: var(--ui-gold-600); --el-button-border-color: var(--ui-gold-600); --el-button-text-color: #fff; }
.report-page :deep(.el-button:focus-visible) { outline: 2px solid var(--ui-blue-600); outline-offset: 2px; }
@media (max-width: 900px) { .report-layout { grid-template-columns: 160px minmax(0, 1fr); gap: 10px; } .report-page-heading { flex-wrap: wrap; gap: 6px; } .report-page-heading p { width: 100%; padding-left: 0; border-left: 0; line-height: 1.5; } }
@media (max-width: 640px) { .report-layout { grid-template-columns: minmax(0, 1fr); } .report-page-heading h1 { font-size: 20px; } }
.report-scope{display:flex;gap:12px;margin:0 0 20px}.report-scope button{display:flex;flex-direction:column;gap:6px;padding:14px 24px;min-width:200px;border:1px solid var(--ui-border);border-radius:10px;background:var(--ui-surface);color:var(--ui-text);text-align:left;cursor:pointer}.report-scope button.active{border-color:var(--ui-blue-600);box-shadow:inset 0 -3px var(--ui-blue-600)}.report-scope strong{font-size:16px}.report-scope span{font-size:12px;color:var(--ui-text-secondary)}@media(max-width:640px){.report-scope button{min-width:0;flex:1;padding:12px}}
</style>
<script lang="ts" setup>
import download from '@/utils/download'
import { checkPermi } from '@/utils/permission'
import { getBusinessErrorMessage } from '@/config/axios/businessError.mjs'
import {
  ProjectReportApi,
  type ProjectReportDefVO,
  type ProjectReportQueryReqVO,
  type ProjectReportQueryRespVO
} from '@/api/project/report'
import {
  createReportExporter,
  createReportQueryRunner,
  runPermittedAction
} from './reportActions.mjs'
import { buildReportQueryRequest, REPORT_FIELD_CODES } from './reportRequest.mjs'
import { buildVisibleReportCatalog, getGroupFieldOptions, getReportCatalogItem, groupReportCatalog } from './reportCatalog.mjs'
import ReportDirectory from './ReportDirectory.vue'
import CompanyCostOverview from '../companyCost/CompanyCostOverview.vue'
const reportScope = ref<'project' | 'company'>('project')
import ReportCriteriaPanel from './ReportCriteriaPanel.vue'
import ReportResultPanel from './ReportResultPanel.vue'
import ReportSummaryCards from './ReportSummaryCards.vue'

defineOptions({ name: 'ProjectReport' })

const REPORT_EXPORT_PERMISSION = 'project:report:export'

interface FilterDraft {
  fieldCode: string
  operator: string
  value: unknown
}

interface SortDraft {
  fieldCode: string
  order: 'asc' | 'desc'
}

const definitionsLoading = ref(false)
const definitionErrorMessage = ref('')
const reportDefinitions = ref<ProjectReportDefVO[]>([])
const visibleReports = computed(() => buildVisibleReportCatalog(reportDefinitions.value))
const reportGroups = computed(() => groupReportCatalog(visibleReports.value))
const selectedReportCode = ref('')
const selectedReport = computed(() => getReportCatalogItem(visibleReports.value, selectedReportCode.value))
const selectedReportName = computed(() => selectedReport.value?.name ?? '')
const groupFieldOptions = computed(() => getGroupFieldOptions(selectedReport.value))
const projectId = ref<string>()
const filterDrafts = ref<FilterDraft[]>([])
const groupBy = ref<string[]>([])
const sortDrafts = ref<SortDraft[]>([])
const today = () => {
  const date = new Date()
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}
const asOfDate = ref(today())
const monthRange = ref<string[]>([])
const queryLoading = ref(false)
const queryErrorMessage = ref('')
const reportResult = ref<ProjectReportQueryRespVO>()
const runReportQueryRequest = createReportQueryRunner()
const exportLoading = ref(false)
const exportErrorMessage = ref('')
const runReportExport = createReportExporter()

const applyDefinitionSort = () => {
  const definition = reportDefinitions.value.find(
    (item) => item.reportCode === selectedReportCode.value
  )
  const fieldCode = String(definition?.sortConfig?.field ?? '')
  const order = String(definition?.sortConfig?.order ?? '')
  sortDrafts.value =
    REPORT_FIELD_CODES.includes(fieldCode) && (order === 'asc' || order === 'desc')
      ? [{ fieldCode, order }]
      : []
}

const loadDefinitions = async () => {
  if (definitionsLoading.value) return
  definitionsLoading.value = true
  definitionErrorMessage.value = ''
  try {
    const data = await ProjectReportApi.getReportDefPage({ pageNo: 1, pageSize: 100 })
    reportDefinitions.value = data.list
    const availableReports = buildVisibleReportCatalog(data.list)
    if (!availableReports.some((definition) => definition.reportCode === selectedReportCode.value)) {
      const initialDefinition = availableReports.find((definition) => definition.defaultFlag) ?? availableReports[0]
      selectedReportCode.value = initialDefinition?.reportCode ?? ''
      applyDefinitionSort()
    }
    if (selectedReportCode.value) await runReportQuery()
  } catch {
    reportDefinitions.value = []
    selectedReportCode.value = ''
    definitionErrorMessage.value = '报表定义加载失败，请重试'
  } finally {
    definitionsLoading.value = false
  }
}

const handleReportChange = () => {
  projectId.value = undefined
  filterDrafts.value = []
  groupBy.value = []
  asOfDate.value = today()
  monthRange.value = []
  queryErrorMessage.value = ''
  exportErrorMessage.value = ''
  reportResult.value = undefined
  applyDefinitionSort()
  void executeReportQuery(true)
}
const selectReport = (reportCode: string) => {
  if (selectedReportCode.value === reportCode) return
  selectedReportCode.value = reportCode
  handleReportChange()
}

const executeReportQuery = async (allowConcurrent: boolean) => {
  if (queryLoading.value && !allowConcurrent) return
  queryErrorMessage.value = ''
  exportErrorMessage.value = ''
  let requestData: ProjectReportQueryReqVO
  try {
    requestData = buildReportQueryRequest({
      reportCode: selectedReportCode.value,
      projectId: projectId.value,
      filters: filterDrafts.value,
      groupBy: groupBy.value,
      sorts: sortDrafts.value,
      asOfDate: asOfDate.value,
      startMonth: monthRange.value?.[0],
      endMonth: monthRange.value?.[1]
    })
  } catch (error) {
    queryErrorMessage.value = error instanceof Error ? error.message : '报表条件无效'
    return
  }

  await runReportQueryRequest({
    request: ProjectReportApi.queryReport,
    requestData,
    onStart: () => {
      queryLoading.value = true
      reportResult.value = undefined
    },
    onSuccess: (data: ProjectReportQueryRespVO) => {
      reportResult.value = data
    },
    onError: (error: unknown) => {
      queryErrorMessage.value = getBusinessErrorMessage(error, '报表查询')
    },
    onFinish: () => {
      queryLoading.value = false
    }
  })
}

const runReportQuery = () => executeReportQuery(false)

const handleExport = () =>
  runPermittedAction({
    checkPermission: checkPermi,
    permission: REPORT_EXPORT_PERMISSION,
    onDenied: () => {
      exportErrorMessage.value =
        '缺少报表导出权限（project:report:export），请联系管理员配置后重试'
    },
    action: async () => {
      if (!selectedReportCode.value) {
        exportErrorMessage.value = '请选择报表后再导出'
        return
      }
      const exportReportCode = selectedReportCode.value
      const exportReportName = selectedReportName.value
      const exportFileName = `${exportReportName || exportReportCode}.xlsx`
      let requestData: ProjectReportQueryReqVO
      try {
        requestData = buildReportQueryRequest({
          reportCode: exportReportCode,
          projectId: projectId.value,
          filters: filterDrafts.value,
          groupBy: groupBy.value,
          sorts: sortDrafts.value,
          asOfDate: asOfDate.value,
      startMonth: monthRange.value?.[0],
      endMonth: monthRange.value?.[1]
        })
      } catch (error) {
        exportErrorMessage.value = error instanceof Error ? error.message : '报表条件无效'
        return
      }
      await runReportExport({
        request: ProjectReportApi.exportReport,
        requestData,
        fileName: exportFileName,
        download: download.excel,
        onStart: () => {
          exportLoading.value = true
          exportErrorMessage.value = ''
        },
        onError: (error: unknown) => {
          exportErrorMessage.value = getBusinessErrorMessage(error, '报表导出')
        },
        onFinish: () => {
          exportLoading.value = false
        }
      })
    }
  })

onMounted(loadDefinitions)
</script>
