<template>
  <ContentWrap>
    <main class="ai-rule-page" aria-labelledby="ai-rule-title">
      <header class="ai-rule-page__hero">
        <div class="ai-rule-page__hero-copy">
          <span class="ai-rule-page__hero-icon"><Icon icon="ep:set-up" /></span>
          <div>
            <p class="ai-rule-page__eyebrow">项目经营中心 · 确定性规则</p>
            <h1 id="ai-rule-title">AI 规则配置</h1>
            <p>配置成本、库存、费用和领料异常的确定性判定条件，为 AI 分析提供稳定、可审计的业务依据。</p>
            <div class="ai-rule-page__scope">
              <span>项目成本</span><span>费用申请</span><span>库存预警</span><span>领料异常</span>
            </div>
          </div>
        </div>
        <el-button
          v-if="canCreate"
          data-test="ai-rule-create"
          type="primary"
          @click="openForm('create')"
        >
          <Icon class="mr-6px" icon="ep:plus" />新增规则
        </el-button>
        <span class="ai-rule-page__trail" aria-hidden="true"><i></i><i></i><i></i></span>
      </header>

      <section class="ai-rule-page__summary" aria-label="规则概览">
        <div class="summary-card">
          <span class="summary-card__icon"><Icon icon="ep:document" /></span>
          <div><small>规则总数</small>
          <strong>{{ total }}</strong>
          <p>符合当前筛选条件</p></div>
        </div>
        <div class="summary-card">
          <span class="summary-card__icon summary-card__icon--success"><Icon icon="ep:circle-check" /></span>
          <div><small>本页已启用</small>
          <strong>{{ enabledCount }}</strong>
          <p>实际运行状态以规则行为准</p></div>
        </div>
        <div class="summary-card">
          <span class="summary-card__icon summary-card__icon--gold"><Icon icon="ep:grid" /></span>
          <div><small>本页业务域</small>
          <strong>{{ scopeCount }}</strong>
          <p>仅确定性业务规则</p></div>
        </div>
        <div class="summary-card summary-card--accent">
          <span class="summary-card__icon"><Icon icon="ep:operation" /></span>
          <div>
            <small>并发保护</small>
            <strong>版本校验</strong>
          </div>
        </div>
      </section>

        <section class="ai-rule-page__filter-card app-filter-card" aria-label="规则筛选">
          <header class="ai-rule-card-heading">
            <div><p>FILTER</p><h2>筛选规则</h2></div>
            <span>按编码、名称、业务对象和状态定位规则</span>
          </header>
          <el-form :model="queryParams" class="app-filter-form" inline @submit.prevent="handleQuery">
            <el-form-item label="规则编码">
              <el-input v-model="queryParams.ruleCode" clearable data-test="ai-rule-filter-code" placeholder="请输入规则编码" />
            </el-form-item>
            <el-form-item label="规则名称">
              <el-input v-model="queryParams.ruleName" clearable data-test="ai-rule-filter-name" placeholder="请输入规则名称" />
            </el-form-item>
            <el-form-item label="业务对象">
              <el-select v-model="queryParams.bizObject" clearable data-test="ai-rule-filter-object" placeholder="全部业务对象">
                <el-option v-for="option in bizObjectOptions" :key="option.value" v-bind="option" />
              </el-select>
            </el-form-item>
            <el-form-item label="启用状态">
              <el-select v-model="queryParams.enabled" clearable data-test="ai-rule-filter-enabled" placeholder="全部状态">
                <el-option :label="'已启用'" :value="true" />
                <el-option :label="'已停用'" :value="false" />
              </el-select>
            </el-form-item>
            <el-form-item>
              <el-button data-test="ai-rule-search" type="primary" @click="handleQuery">搜索</el-button>
              <el-button data-test="ai-rule-reset" @click="resetQuery">重置</el-button>
            </el-form-item>
          </el-form>
        </section>

        <div v-if="listError" class="ai-rule-page__error" role="alert">
          <el-alert data-test="ai-rule-list-error" :closable="false" :title="listError" type="error" />
          <el-button data-test="ai-rule-retry" plain type="primary" @click="retryList">重试加载规则</el-button>
        </div>

        <section class="ai-rule-page__data-card" aria-label="规则列表">
          <header class="ai-rule-data-heading">
            <div><p>RULE LIBRARY</p><h2>规则库</h2><span>规则启停、编辑和删除均由现有权限与版本校验控制</span></div>
            <div class="ai-rule-result"><span>共</span><strong>{{ total }}</strong><small>条</small></div>
          </header>
          <el-table v-loading="loading" :data="list" class="ai-rule-table" row-key="id" table-layout="auto">
            <el-table-column label="规则" min-width="210">
              <template #default="{ row }">
                <div class="rule-identity"><strong>{{ row.ruleName }}</strong><span>{{ row.ruleCode }}</span></div>
              </template>
            </el-table-column>
            <el-table-column label="业务范围" min-width="160">
              <template #default="{ row }">
                <div class="rule-scope"><strong>{{ getBizObjectLabel(row.bizObject) }}</strong><span>{{ getAnalysisTypeLabel(row.analysisType) }}</span></div>
              </template>
            </el-table-column>
            <el-table-column label="判定条件" min-width="330">
              <template #default="{ row }">
                <div v-if="getRuleConfigEntries(row.ruleConfig).length" class="rule-config-list">
                  <span v-for="item in getRuleConfigEntries(row.ruleConfig)" :key="item.key"><small>{{ item.label }}</small><strong>{{ item.value }}</strong></span>
                </div>
                <span v-else class="rule-config-empty">暂无可读判定条件</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag :type="row.enabled ? 'success' : 'info'">{{ row.enabled ? '已启用' : '已停用' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="版本" width="110">
              <template #default="{ row }"><span class="rule-version">V{{ row.version }}</span></template>
            </el-table-column>
            <el-table-column label="操作" fixed="right" width="270">
              <template #default="{ row }">
                <el-button data-test="ai-rule-detail" link type="primary" @click="openDetail(row)">详情</el-button>
                <el-button v-if="canUpdate" data-test="ai-rule-edit" link type="primary" @click="openForm('update', row)">编辑</el-button>
                <el-button v-if="canUpdate" data-test="ai-rule-toggle" link type="primary" @click="toggleEnabled(row)">
                  {{ row.enabled ? '停用' : '启用' }}
                </el-button>
                <el-button v-if="canDelete" data-test="ai-rule-delete" link type="danger" @click="openDelete(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div v-if="!loading && !list.length" class="ai-rule-page__empty" data-test="ai-rule-empty"><span><Icon icon="ep:document" /></span><strong>暂无 AI 规则</strong><p>可调整筛选条件，或新增一条受支持的确定性业务规则。</p></div>
          <Pagination
            v-if="total > queryParams.pageSize"
            v-model:page="queryParams.pageNo"
            v-model:limit="queryParams.pageSize"
            :total="total"
            @pagination="loadPage"
          />
        </section>
    </main>
  </ContentWrap>

  <el-dialog v-model="formVisible" class="ai-rule-dialog" data-test="ai-rule-form-dialog" :title="formMode === 'create' ? '新增 AI 规则' : '编辑 AI 规则'" width="780px">
    <el-alert v-if="formError" data-test="ai-rule-form-error" :closable="false" :title="formError" type="error" />
    <el-form ref="formRef" :model="formData" :rules="formRules" label-width="110px">
      <section class="ai-rule-form-section">
        <header><span>01</span><div><h3>基础信息</h3><p>用于识别规则及限定其作用业务域</p></div></header>
        <el-form-item label="规则编码" prop="ruleCode">
          <el-input v-model="formData.ruleCode" data-test="ai-rule-form-code" maxlength="64" />
        </el-form-item>
        <el-form-item label="规则名称" prop="ruleName">
          <el-input v-model="formData.ruleName" data-test="ai-rule-form-name" maxlength="100" />
        </el-form-item>
        <el-form-item label="业务对象" prop="bizObject">
          <el-select v-model="formData.bizObject" data-test="ai-rule-form-object">
            <el-option v-for="option in bizObjectOptions" :key="option.value" v-bind="option" />
          </el-select>
        </el-form-item>
        <el-form-item label="分析类型" prop="analysisType">
          <el-select v-model="formData.analysisType" data-test="ai-rule-form-analysis">
            <el-option v-for="option in analysisTypeOptions" :key="option" :label="getAnalysisTypeLabel(option)" :value="option" />
          </el-select>
        </el-form-item>
      </section>
      <section class="ai-rule-form-section">
        <header><span>02</span><div><h3>判定条件</h3><p>仅提供当前业务对象支持的结构化判定条件</p></div></header>
        <el-form-item v-for="key in configKeys" :key="key" :label="thresholdLabels[key] || key">
          <el-input v-model="formData.ruleConfig[key]" :data-test="`ai-rule-config-${key}`" inputmode="decimal" />
        </el-form-item>
        <el-alert v-if="!configKeys.length" :closable="false" title="当前场景没有受支持的可编辑条件" type="warning" />
        <el-form-item label="排序">
          <el-input v-model="formData.sortNo" data-test="ai-rule-form-sort" inputmode="numeric" />
        </el-form-item>
      </section>
    </el-form>
    <template #footer>
      <el-button :disabled="formLoading" @click="formVisible = false">取消</el-button>
      <el-button data-test="ai-rule-form-submit" :disabled="formLoading" :loading="formLoading" type="primary" @click="submitForm">
        保存
      </el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="detailVisible" data-test="ai-rule-detail-dialog" title="AI 规则详情" width="760px">
    <div v-if="detailError" class="ai-rule-page__error" role="alert">
      <el-alert data-test="ai-rule-detail-error" :closable="false" :title="detailError" type="error" />
      <el-button data-test="ai-rule-detail-retry" @click="retryDetail">重试加载详情</el-button>
    </div>
    <div v-if="detailRule" v-loading="detailLoading" class="ai-rule-detail">
      <section class="ai-rule-detail__hero">
        <div><p>{{ detailRule.ruleCode }}</p><h3>{{ detailRule.ruleName }}</h3><span>{{ getBizObjectLabel(detailRule.bizObject) }} · {{ getAnalysisTypeLabel(detailRule.analysisType) }}</span></div>
        <el-tag :type="detailRule.enabled ? 'success' : 'info'">{{ detailRule.enabled ? '已启用' : '已停用' }}</el-tag>
      </section>
      <dl class="ai-rule-detail__meta">
        <div><dt>规则版本</dt><dd>V{{ detailRule.version }}</dd></div>
        <div><dt>规则类型</dt><dd>确定性判定规则</dd></div>
        <div><dt>排序值</dt><dd>{{ detailRule.sortNo }}</dd></div>
      </dl>
      <section class="ai-rule-detail__conditions">
        <header><Icon icon="ep:operation" /><div><h4>判定条件</h4></div></header>
        <div v-if="getRuleConfigEntries(detailRule.ruleConfig).length" class="ai-rule-detail__condition-grid">
          <article v-for="item in getRuleConfigEntries(detailRule.ruleConfig)" :key="item.key"><span>{{ item.label }}</span><strong>{{ item.value }}</strong></article>
        </div>
        <el-empty v-else description="暂无可读判定条件" />
      </section>
    </div>
  </el-dialog>

  <el-dialog v-model="deleteVisible" data-test="ai-rule-delete-dialog" title="删除 AI 规则" width="520px">
    <el-alert v-if="deleteError" data-test="ai-rule-delete-error" :closable="false" :title="deleteError" type="error" />
    <p>删除采用逻辑删除，删除后保留操作审计记录。请输入删除原因。</p>
    <el-input v-model="deleteReason" data-test="ai-rule-delete-reason" maxlength="500" type="textarea" />
    <template #footer>
      <el-button :disabled="deleteLoading" @click="deleteVisible = false">取消</el-button>
      <el-button data-test="ai-rule-delete-submit" :disabled="deleteLoading" :loading="deleteLoading" type="danger" @click="submitDelete">
        确认删除
      </el-button>
    </template>
  </el-dialog>
</template>

<script lang="ts" setup>
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import type { FormInstance, FormRules } from 'element-plus'
import { cloneDeep } from 'lodash-es'
import {
  ProjectAiRuleApi,
  type ProjectAiRuleConfigValue,
  type ProjectAiRuleId,
  type ProjectAiRulePageReqVO,
  type ProjectAiRuleSaveReqVO,
  type ProjectAiRuleVO
} from '@/api/project/ai/rule'
import { getBusinessErrorMessage } from '@/config/axios/businessError.mjs'
import { checkPermi } from '@/utils/permission'

defineOptions({ name: 'ProjectAiRule' })

type RuleFormData = {
  id?: ProjectAiRuleId
  version?: ProjectAiRuleId
  ruleCode: string
  ruleName: string
  bizObject: string
  analysisType: string
  ruleType: string
  ruleConfig: Record<string, string>
  enabled: boolean
  sortNo: string
}
type RuleFormSource = ProjectAiRuleVO | (Partial<RuleFormData> & { promptTemplate?: string })
type RuleConfigScope = Pick<RuleFormData, 'bizObject' | 'analysisType' | 'ruleType'>

const message = useMessage()
const canCreate = computed(() => checkPermi(['project:ai-rule:create']))
const canUpdate = computed(() => checkPermi(['project:ai-rule:update']))
const canDelete = computed(() => checkPermi(['project:ai-rule:delete']))
const bizObjectOptions = [
  { label: '项目', value: 'project' },
  { label: '费用申请', value: 'cost_apply' },
  { label: '领料申请', value: 'material_requisition' },
  { label: '库存', value: 'inventory' }
]
const analysisTypeByBizObject: Record<string, string> = {
  project: 'project_risk',
  cost_apply: 'cost_apply_risk',
  material_requisition: 'material_requisition_risk',
  inventory: 'inventory_warning'
}
const analysisTypeLabels: Record<string, string> = {
  project_risk: '项目成本风险',
  cost_apply_risk: '费用申请异常',
  material_requisition_risk: '领料价格异常',
  inventory_warning: '库存出库预警'
}
const thresholdKeys: Record<string, string[]> = {
  'project:project_risk': ['totalCostRateMediumThreshold', 'totalCostRateHighThreshold', 'paymentLagThreshold'],
  'cost_apply:cost_apply_risk': ['applyAmountRateMediumThreshold', 'applyAmountRateHighThreshold', 'projectedCostRateHighThreshold'],
  'material_requisition:material_requisition_risk': ['referencePriceRateMediumThreshold'],
  'inventory:inventory_warning': ['frequentOutboundCountThreshold']
}
const thresholdLabels: Record<string, string> = {
  totalCostRateMediumThreshold: '成本率预警阈值',
  totalCostRateHighThreshold: '成本率高风险阈值',
  paymentLagThreshold: '回款滞后阈值',
  applyAmountRateMediumThreshold: '费用申请占比预警阈值',
  applyAmountRateHighThreshold: '费用申请占比高风险阈值',
  projectedCostRateHighThreshold: '预计成本率高风险阈值',
  referencePriceRateMediumThreshold: '参考价偏差阈值',
  frequentOutboundCountThreshold: '频繁出库次数阈值'
}
const unsupportedRuleEditMessage = '当前规则场景没有受支持的可编辑字段，已阻止编辑以保护现有配置'
const queryParams = reactive<ProjectAiRulePageReqVO>({ pageNo: 1, pageSize: 10, ruleType: 'threshold' })
const list = ref<ProjectAiRuleVO[]>([])
const total = ref(0)
const loading = ref(false)
const listError = ref('')
const formRef = ref<FormInstance>()
const formVisible = ref(false)
const formLoading = ref(false)
const formError = ref('')
const formMode = ref<'create' | 'update'>('create')
const formData = reactive<RuleFormData>(createEmptyForm())
const originalRuleConfig = ref<Record<string, ProjectAiRuleConfigValue>>({})
const originalPromptTemplate = ref<string>()
const detailVisible = ref(false)
const detailRule = ref<ProjectAiRuleVO>()
const detailError = ref('')
const detailLoading = ref(false)
const deleteVisible = ref(false)
const deleteLoading = ref(false)
const deleteError = ref('')
const deleteReason = ref('')
const deleteTarget = ref<ProjectAiRuleVO>()

const formRules: FormRules = {
  ruleCode: [{ required: true, message: '请输入规则编码', trigger: 'blur' }],
  ruleName: [{ required: true, message: '请输入规则名称', trigger: 'blur' }],
  bizObject: [{ required: true, message: '请选择业务对象', trigger: 'change' }],
  analysisType: [{ required: true, message: '请选择分析类型', trigger: 'change' }]
}

const getEditableConfigKeys = ({ bizObject, analysisType, ruleType }: RuleConfigScope) =>
  ruleType === 'threshold' ? thresholdKeys[`${bizObject}:${analysisType}`] || [] : []
const isRuleEditable = (source: RuleConfigScope) => getEditableConfigKeys(source).length > 0
const analysisTypeOptions = computed(() => [analysisTypeByBizObject[formData.bizObject] || formData.analysisType])
const configKeys = computed(() => getEditableConfigKeys(formData))
const enabledCount = computed(() => list.value.filter((row) => row.enabled).length)
const scopeCount = computed(() => new Set(list.value.map((row) => row.bizObject)).size)

function createEmptyForm(): RuleFormData {
  return {
    ruleCode: '', ruleName: '', bizObject: 'project', analysisType: 'project_risk', ruleType: 'threshold',
    ruleConfig: {}, enabled: true, sortNo: '0'
  }
}

const toText = (value: unknown) => value == null ? '' : String(value)
const getBizObjectLabel = (value: string) => bizObjectOptions.find((option) => option.value === value)?.label || value
const getAnalysisTypeLabel = (value: string) => analysisTypeLabels[value] || value
const getRuleConfigLabel = (key: string) => thresholdLabels[key] || key
const formatRuleConfigValue = (value: ProjectAiRuleConfigValue): string => {
  if (value == null || value === '') return '空'
  if (Array.isArray(value)) return value.length ? value.map(formatRuleConfigValue).join('、') : '无'
  if (typeof value === 'object') {
    const entries = Object.entries(value)
    if (!entries.length) return '无'
    return `（${entries.map(([key, item]) => `${getRuleConfigLabel(key)}：${formatRuleConfigValue(item)}`).join('；')}）`
  }
  if (typeof value === 'boolean') return value ? '是' : '否'
  return typeof value === 'number' ? formatDecimalDisplay(value) : String(value)
}
const getRuleConfigEntries = (config: Record<string, ProjectAiRuleConfigValue> | undefined) =>
  Object.entries(config || {}).map(([key, value]) => ({
    key,
    label: getRuleConfigLabel(key),
    value: formatRuleConfigValue(value)
  }))
const setFormData = (data?: RuleFormSource) => {
  Object.assign(formData, createEmptyForm(), data || {})
  originalRuleConfig.value = cloneDeep(data?.ruleConfig || {})
  originalPromptTemplate.value = data?.promptTemplate
  formData.ruleConfig = Object.fromEntries(getEditableConfigKeys(formData).map(
    (key) => [key, toText(originalRuleConfig.value[key])]
  ))
  formData.sortNo = toText(data?.sortNo || 0)
}
const buildRuleConfig = (): Record<string, ProjectAiRuleConfigValue> => {
  if (!configKeys.value.length) throw new Error(unsupportedRuleEditMessage)
  const nextConfig = cloneDeep(originalRuleConfig.value)
  for (const key of configKeys.value) nextConfig[key] = toText(formData.ruleConfig[key]).trim()
  return nextConfig
}
const buildPayload = (enabled = formData.enabled): ProjectAiRuleSaveReqVO => {
  const payload: ProjectAiRuleSaveReqVO = {
    ruleCode: formData.ruleCode.trim(), ruleName: formData.ruleName.trim(), bizObject: formData.bizObject,
    analysisType: formData.analysisType, ruleType: 'threshold', ruleConfig: buildRuleConfig(),
    enabled, sortNo: Number(formData.sortNo || 0)
  }
  if (formMode.value === 'update') {
    payload.id = formData.id == null ? undefined : String(formData.id)
    payload.expectedVersion = formData.version == null ? undefined : String(formData.version)
    payload.promptTemplate = originalPromptTemplate.value
  }
  return payload
}

const loadPage = async () => {
  if (loading.value) return
  loading.value = true
  listError.value = ''
  try {
    const result = await ProjectAiRuleApi.getRulePage({ ...queryParams })
    list.value = result?.list || []
    total.value = result?.total || 0
  } catch (error) {
    listError.value = getBusinessErrorMessage(error, '规则列表加载')
  } finally {
    loading.value = false
  }
}
const retryList = () => loadPage()
const handleQuery = () => { queryParams.pageNo = 1; return loadPage() }
const resetQuery = () => {
  Object.assign(queryParams, { pageNo: 1, pageSize: 10, ruleCode: undefined, ruleName: undefined, bizObject: undefined, analysisType: undefined, enabled: undefined, ruleType: 'threshold' })
  return loadPage()
}

const openForm = async (mode: 'create' | 'update', row?: ProjectAiRuleVO) => {
  if ((mode === 'create' && !canCreate.value) || (mode === 'update' && !canUpdate.value) || formLoading.value) return
  if (mode === 'update' && row && !isRuleEditable(row)) {
    listError.value = unsupportedRuleEditMessage
    return
  }
  formMode.value = mode
  formError.value = ''
  setFormData(mode === 'update' && row ? row : undefined)
  formVisible.value = true
  if (mode === 'update' && row) {
    try {
      const detail = await ProjectAiRuleApi.getRule(row.id)
      if (detail && !isRuleEditable(detail)) {
        formVisible.value = false
        listError.value = unsupportedRuleEditMessage
        return
      }
      if (detail) setFormData(detail)
    } catch (error) {
      formError.value = getBusinessErrorMessage(error, '规则详情加载')
    }
  }
}
const submitForm = async () => {
  if (formLoading.value) return
  const valid = await formRef.value?.validate()
  if (valid === false) return
  let payload: ProjectAiRuleSaveReqVO
  try { payload = buildPayload() } catch (error) { formError.value = error instanceof Error ? error.message : '规则配置无效'; return }
  formLoading.value = true
  formError.value = ''
  try {
    const result = formMode.value === 'create'
      ? await ProjectAiRuleApi.createRule(payload)
      : await ProjectAiRuleApi.updateRule(payload)
    if (!result) throw new Error('规则保存未返回成功结果')
    formVisible.value = false
    message.success(formMode.value === 'create' ? '规则创建成功' : '规则更新成功')
    await loadPage()
  } catch (error) {
    formError.value = getBusinessErrorMessage(error, '规则保存')
  } finally { formLoading.value = false }
}

const openDetail = async (row: ProjectAiRuleVO) => {
  detailVisible.value = true
  detailRule.value = row
  detailError.value = ''
  detailLoading.value = true
  try {
    const detail = await ProjectAiRuleApi.getRule(row.id)
    if (detail) detailRule.value = detail
  } catch (error) {
    detailError.value = getBusinessErrorMessage(error, '规则详情加载')
  } finally { detailLoading.value = false }
}
const retryDetail = () => detailRule.value && openDetail(detailRule.value)
const openDelete = (row: ProjectAiRuleVO) => {
  if (!canDelete.value || deleteLoading.value) return
  deleteTarget.value = row; deleteReason.value = ''; deleteError.value = ''; deleteVisible.value = true
}
const submitDelete = async () => {
  if (deleteLoading.value) return
  const reason = deleteReason.value.trim()
  if (!reason) { deleteError.value = '请输入删除原因'; return }
  if (!deleteTarget.value) return
  deleteLoading.value = true; deleteError.value = ''
  try {
    const result = await ProjectAiRuleApi.deleteRule(deleteTarget.value.id, reason)
    if (!result) throw new Error('规则删除未返回成功结果')
    deleteVisible.value = false
    message.success('规则已逻辑删除')
    await loadPage()
  } catch (error) { deleteError.value = getBusinessErrorMessage(error, '规则删除')
  } finally { deleteLoading.value = false }
}
const toggleEnabled = async (row: ProjectAiRuleVO) => {
  if (formLoading.value || !canUpdate.value) return
  if (!isRuleEditable(row)) {
    listError.value = unsupportedRuleEditMessage
    return
  }
  formLoading.value = true; listError.value = ''
  try {
    const payload = buildRowPayload(row, !row.enabled)
    const result = await ProjectAiRuleApi.updateRule(payload)
    if (!result) throw new Error('规则状态更新未返回成功结果')
    message.success(row.enabled ? '规则已停用' : '规则已启用')
    await loadPage()
  } catch (error) { listError.value = getBusinessErrorMessage(error, '规则状态更新')
  } finally { formLoading.value = false }
}
const buildRowPayload = (row: ProjectAiRuleVO, enabled: boolean): ProjectAiRuleSaveReqVO => ({
  id: String(row.id), expectedVersion: String(row.version), ruleCode: row.ruleCode, ruleName: row.ruleName,
  bizObject: row.bizObject, analysisType: row.analysisType, ruleType: row.ruleType,
  ruleConfig: cloneDeep(row.ruleConfig), promptTemplate: row.promptTemplate, enabled, sortNo: row.sortNo
})

watch(() => formData.bizObject, (value) => {
  if (formMode.value === 'create') formData.analysisType = analysisTypeByBizObject[value] || ''
})
onMounted(() => { void loadPage() })
</script>

<style lang="scss" scoped>
.ai-rule-page { display: grid; min-height: 650px; gap: 16px; color: var(--ui-text); }
.ai-rule-page__hero { position: relative; display: flex; min-height: 170px; align-items: center; justify-content: space-between; gap: 30px; padding: 26px 30px 38px; overflow: hidden; border: 1px solid rgb(230 185 92 / 24%); border-radius: var(--ui-radius-lg); color: #fff; background: radial-gradient(circle at 96% -55%, rgb(230 185 92 / 34%), transparent 42%), linear-gradient(118deg, var(--ui-navy-950), var(--ui-navy-900) 68%, var(--ui-navy-800)); box-shadow: var(--ui-shadow-float); }
.ai-rule-page__hero-copy { position: relative; z-index: 2; display: flex; max-width: 820px; align-items: flex-start; gap: 16px; }
.ai-rule-page__hero-icon { display: inline-flex; width: 50px; height: 50px; flex: 0 0 50px; align-items: center; justify-content: center; border: 1px solid rgb(255 255 255 / 17%); border-radius: 14px; color: var(--ui-gold-400); background: rgb(255 255 255 / 8%); font-size: 25px; }
.ai-rule-page__eyebrow { margin: 0 0 6px; color: var(--ui-gold-400); font-size: 11px; font-weight: 700; letter-spacing: .12em; }
.ai-rule-page__hero h1 { margin: 0; color: #fff; font-size: clamp(27px, 3vw, 36px); line-height: 1.2; letter-spacing: -.02em; }
.ai-rule-page__hero-copy p:nth-of-type(2) { max-width: 760px; margin: 9px 0 0; color: rgb(255 255 255 / 72%); font-size: 13px; line-height: 1.65; }
.ai-rule-page__hero > :deep(.el-button) { position: relative; z-index: 2; min-height: 42px; font-weight: 700; }
.ai-rule-page__scope { display: flex; flex-wrap: wrap; gap: 7px; margin-top: 15px; }
.ai-rule-page__scope span { padding: 4px 9px; border: 1px solid rgb(255 255 255 / 14%); border-radius: 999px; color: rgb(255 255 255 / 74%); background: rgb(255 255 255 / 7%); font-size: 11px; }
.ai-rule-page__trail { position: absolute; right: 30px; bottom: 8px; left: 30px; height: 1px; background: linear-gradient(90deg, var(--ui-gold-400), rgb(230 185 92 / 0%)); }
.ai-rule-page__trail i { position: absolute; bottom: -4px; width: 9px; height: 9px; border: 2px solid var(--ui-gold-400); border-radius: 50%; background: var(--ui-navy-900); }
.ai-rule-page__trail i:nth-child(1) { left: 16%; } .ai-rule-page__trail i:nth-child(2) { left: 48%; } .ai-rule-page__trail i:nth-child(3) { left: 79%; }
.ai-rule-page__summary { position: relative; z-index: 3; display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; margin: -30px 18px 0; }
.summary-card { display: grid; min-width: 0; min-height: 104px; grid-template-columns: 42px minmax(0, 1fr); align-items: center; gap: 13px; padding: 15px 17px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.summary-card__icon { display: inline-flex; width: 42px; height: 42px; align-items: center; justify-content: center; border-radius: 12px; color: var(--ui-blue-600); background: rgb(40 120 232 / 9%); font-size: 21px; }
.summary-card__icon--success { color: var(--ui-success); background: rgb(31 157 106 / 10%); }
.summary-card__icon--gold, .summary-card--accent .summary-card__icon { color: var(--ui-gold-700); background: var(--ui-gold-050); }
.summary-card div { min-width: 0; }
.summary-card small { color: var(--ui-text-secondary); font-size: 11px; }
.summary-card strong { display: block; margin-top: 3px; overflow: hidden; color: var(--ui-navy-950); font-family: var(--ui-font-number, 'DIN Alternate', sans-serif); font-size: 22px; line-height: 1.2; text-overflow: ellipsis; white-space: nowrap; }
.summary-card p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 10px; }
.summary-card--accent { border-color: #ead8b7; background: linear-gradient(135deg, var(--ui-gold-050), #fff 78%); }
.ai-rule-page__filter-card, .ai-rule-page__data-card { overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.ai-rule-card-heading, .ai-rule-data-heading { display: flex; align-items: flex-end; justify-content: space-between; gap: 18px; padding: 18px 22px; border-bottom: 1px solid var(--ui-border); }
.ai-rule-card-heading p, .ai-rule-data-heading p { margin: 0; color: var(--ui-gold-700); font-size: 10px; font-weight: 700; letter-spacing: .13em; }
.ai-rule-card-heading h2, .ai-rule-data-heading h2 { margin: 4px 0 0; color: var(--ui-navy-950); font-size: 17px; }
.ai-rule-card-heading > span, .ai-rule-data-heading > div:first-child > span { color: var(--ui-text-secondary); font-size: 11px; }
.ai-rule-page__filter-card :deep(.el-form) { padding: 18px 22px 2px; }
.ai-rule-page__filter-card :deep(.el-form-item) { margin-right: 16px; }
.ai-rule-page__filter-card :deep(.el-input), .ai-rule-page__filter-card :deep(.el-select) { width: 190px; }
.ai-rule-page__error { display: flex; align-items: center; gap: 12px; }
.ai-rule-page__error :deep(.el-alert) { flex: 1; }
.ai-rule-result { display: flex; min-width: 104px; align-items: baseline; justify-content: flex-end; gap: 5px; padding-left: 18px; border-left: 1px solid var(--ui-border); color: var(--ui-text-secondary); }
.ai-rule-result strong { color: var(--ui-navy-950); font-family: var(--ui-font-number, 'DIN Alternate', sans-serif); font-size: 26px; }
.ai-rule-result span, .ai-rule-result small { font-size: 11px; }
.ai-rule-table :deep(th.el-table__cell) { height: 44px; color: var(--ui-navy-800); background: var(--ui-canvas); font-size: 12px; }
.ai-rule-table :deep(td.el-table__cell) { min-height: 54px; color: var(--ui-text); font-size: 13px; }
.rule-identity, .rule-scope { display: grid; gap: 5px; }
.rule-identity strong, .rule-scope strong { color: var(--ui-navy-900); font-size: 13px; }
.rule-identity span { width: max-content; max-width: 100%; padding: 3px 7px; overflow: hidden; border-radius: 5px; color: var(--ui-text-secondary); background: var(--ui-canvas); font-family: var(--ui-font-number, monospace); font-size: 10px; text-overflow: ellipsis; white-space: nowrap; }
.rule-scope span { color: var(--ui-text-secondary); font-size: 11px; }
.rule-config-list { display: flex; flex-wrap: wrap; gap: 6px; }
.rule-config-list > span { display: inline-flex; max-width: 100%; align-items: center; gap: 5px; padding: 5px 7px; border: 1px solid #e6edf5; border-radius: 6px; background: #fbfcfe; }
.rule-config-list small { color: var(--ui-text-secondary); font-size: 10px; }
.rule-config-list strong { color: var(--ui-text); font-size: 11px; font-weight: 700; overflow-wrap: anywhere; }
.rule-config-empty { color: var(--ui-text-secondary); font-size: 11px; }
.rule-version { color: var(--ui-navy-800); font-family: var(--ui-font-number, monospace); font-weight: 700; }
.ai-rule-page__empty { display: grid; justify-items: center; gap: 7px; padding: 46px 20px; color: var(--ui-text-secondary); text-align: center; }
.ai-rule-page__empty > span { display: inline-flex; width: 52px; height: 52px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-blue-600); background: var(--ui-canvas); font-size: 23px; }
.ai-rule-page__empty strong { color: var(--ui-text); font-size: 15px; }
.ai-rule-page__empty p { margin: 0; font-size: 12px; }
.ai-rule-form-section { margin: 14px 0; padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.ai-rule-form-section > header { display: flex; align-items: center; gap: 10px; margin-bottom: 18px; }
.ai-rule-form-section > header > span { display: inline-flex; width: 32px; height: 32px; flex: 0 0 32px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-gold-700); background: var(--ui-gold-050); font-family: var(--ui-font-number, sans-serif); font-size: 11px; font-weight: 700; }
.ai-rule-form-section h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }
.ai-rule-form-section p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 11px; }
.ai-rule-detail { display: grid; gap: 15px; }
.ai-rule-detail__hero { display: flex; align-items: flex-start; justify-content: space-between; gap: 18px; padding: 20px; border-radius: var(--ui-radius-md); color: #fff; background: linear-gradient(120deg, var(--ui-navy-950), var(--ui-navy-800)); }
.ai-rule-detail__hero p { margin: 0; color: var(--ui-gold-400); font-family: var(--ui-font-number, monospace); font-size: 11px; }
.ai-rule-detail__hero h3 { margin: 6px 0 0; color: #fff; font-size: 20px; }
.ai-rule-detail__hero span { display: block; margin-top: 6px; color: rgb(255 255 255 / 68%); font-size: 12px; }
.ai-rule-detail__meta { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 24px; margin: 0; padding: 4px 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); }
.ai-rule-detail__meta div { display: grid; grid-template-columns: 100px 1fr; gap: 12px; padding: 12px 0; border-bottom: 1px dashed var(--ui-border); }
.ai-rule-detail__meta dt { color: var(--ui-text-secondary); font-size: 12px; }
.ai-rule-detail__meta dd { margin: 0; color: var(--ui-text); font-size: 13px; font-weight: 600; }
.ai-rule-detail__conditions { padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-canvas); }
.ai-rule-detail__conditions > header { display: flex; align-items: center; gap: 9px; margin-bottom: 13px; color: var(--ui-blue-600); }
.ai-rule-detail__conditions h4 { margin: 0; color: var(--ui-navy-900); font-size: 14px; }
.ai-rule-detail__condition-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 9px; }
.ai-rule-detail__condition-grid article { display: grid; gap: 7px; padding: 12px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-sm); background: var(--ui-surface); }
.ai-rule-detail__condition-grid span { color: var(--ui-text-secondary); font-size: 11px; }
.ai-rule-detail__condition-grid strong { color: var(--ui-text); font-size: 13px; overflow-wrap: anywhere; }
:deep(.el-button:focus-visible), :deep(.el-input__wrapper:focus-within), :deep(.el-select:focus-within) { outline: 2px solid var(--ui-gold-400); outline-offset: 2px; }
@media (max-width: 1279px) { .ai-rule-page__summary { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 900px) { .ai-rule-page__hero { align-items: flex-start; flex-direction: column; } .ai-rule-page__summary { margin: 0; } .ai-rule-card-heading, .ai-rule-data-heading { align-items: flex-start; flex-direction: column; } }
@media (max-width: 680px) { .ai-rule-page__hero { padding: 22px 20px 32px; } .ai-rule-page__hero-copy { flex-direction: column; } .ai-rule-page__summary { grid-template-columns: 1fr; } .ai-rule-detail__meta, .ai-rule-detail__condition-grid { grid-template-columns: 1fr; } }
@media (prefers-reduced-motion: reduce) { .ai-rule-page *, .ai-rule-page *::before, .ai-rule-page *::after { scroll-behavior: auto !important; transition-duration: .01ms !important; animation-duration: .01ms !important; animation-iteration-count: 1 !important; } }
</style>
