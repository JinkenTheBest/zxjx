<template>
  <main class="project-business">
    <template v-if="!formVisible && !detailVisible">
      <van-nav-bar title="项目档案" left-arrow @click-left="goBack(router)" />
      <header class="project-overview business-card">
        <div class="project-card-heading">
          <div><span class="project-eyebrow">项目工作台</span><h1>项目档案</h1></div>
          <span class="project-status">项目管理</span>
        </div>
        <p>查看项目资料、验收进度与当前状态。</p>
        <StatusCountCards :states="projectStates" :request="{ url: '/project/base/page', params: { keyword: searchedKeyword || undefined } }" :refresh-key="statusRefresh" />
      </header>
      <section class="business-card project-search-card">
        <div class="project-card-heading">
          <h2>项目查询</h2>
          <van-button v-if="can('project:base:create')" size="small" type="primary" icon="plus" @click="edit()">新建项目</van-button>
        </div>
        <van-search v-model="keyword" placeholder="项目名称或编号" @search="search" />
      </section>
      <p v-if="error" class="business-error">
        {{ error }}
        <button @click="load">重试</button>
      </p>
      <van-loading v-if="loading" vertical>加载中</van-loading>
      <template v-else>
        <article v-for="row in rows" :key="row.id" class="business-card">
          <div class="project-card-heading">
            <h2>{{ row.projectName }}</h2>
            <span class="project-status">{{ statusLabel(row.status) }}</span>
          </div>
          <p class="project-code">{{ row.projectCode }}</p>
          <dl class="project-facts">
            <div><dt>客户</dt><dd>{{ row.customerName || '—' }}</dd></div>
            <div><dt>产品</dt><dd>{{ row.productName || '—' }}</dd></div>
          </dl>
          <div class="project-metrics project-metrics-three">
            <div><span>产品数量 / {{ row.productUnit || '单位未设置' }}</span><strong>{{ formatDisplayNumber(row.productQty) }}</strong></div>
            <div><span>验收合格</span><strong>{{ formatDisplayNumber(row.acceptedQualifiedQty ?? '—') }}</strong></div>
            <div><span>验收进度</span><strong>{{ formatDisplayNumber(row.acceptanceProgressPercent ?? '—') }}%</strong></div>
          </div>
          <div class="business-actions project-card-actions">
            <van-button size="small" @click="showDetail(row.id)">详情</van-button>
            <van-button
              v-if="can('project:base:update')"
              size="small"
              type="primary"
              plain
              @click="edit(row.id)"
            >
              编辑
            </van-button>
          </div>
        </article>
        <van-empty v-if="!rows.length && !error" description="暂无项目" />
        <van-pagination
          v-model="pageNo"
          class="business-pagination"
          :total-items="total"
          :items-per-page="10"
          @change="load"
        />
      </template>
    </template>
    <section v-if="formVisible" class="business-form-page mobile-business-form-page">
      <van-nav-bar
        :title="form.id ? '编辑项目' : '新建项目'"
        left-arrow
        left-text="返回列表"
        @click-left="formVisible = false"
      />
      <van-form class="business-form" @submit="save">
        <section class="business-form-card">
          <h2>项目与产品</h2>
          <van-field v-model="form.projectName" label="项目名称" required :rules="required" />
          <van-field label="项目类型">
            <template #input>
              <van-radio-group v-model="form.projectType" direction="horizontal">
                <van-radio name="REPAIR">维修</van-radio>
                <van-radio name="PROCESS">制作</van-radio>
              </van-radio-group>
            </template>
          </van-field>
          <van-field v-model="form.customerName" label="客户名称" />
          <van-field v-model="form.productName" label="产品名称" />
          <van-field v-model="form.specModel" label="规格型号" />
          <van-field
            v-model="form.productQty"
            type="number"
            label="产品数量"
            required
            :rules="[{ validator: (v: string) => Number(v) > 0, message: '数量须大于0' }]"
          />
          <van-field v-model="form.productUnit" label="产品单位" />
        </section>
        <section class="business-form-card">
          <h2>计划与合同</h2>
          <van-field v-model="form.contractAmount" type="number" label="合同金额" />
          <van-field v-model="form.startDate" type="date" label="开工日期" />
          <van-field v-model="form.planFinishDate" type="date" label="计划完工" />
        </section>
        <section class="business-form-card">
          <CustomFieldsEditor v-model="form.customData" />
          <van-field v-model="form.remark" type="textarea" label="备注" maxlength="500" autosize />
        </section>
        <p v-if="formError" class="business-error">{{ formError }}</p>
        <van-button block type="primary" native-type="submit" :loading="saving">保存</van-button>
      </van-form>
    </section>
    <section v-if="detailVisible && detail" class="business-form-page mobile-business-form-page">
      <van-nav-bar title="项目详情" left-arrow left-text="返回列表" @click-left="detailVisible = false" />
      <header class="project-overview business-card">
        <div class="project-card-heading">
          <div><span class="project-eyebrow">项目档案</span><h1>{{ detail.projectName }}</h1></div>
          <span class="project-status">{{ statusLabel(detail.status) }}</span>
        </div>
        <p>{{ detail.customerName || '客户信息暂缺' }}</p>
      </header>
      <section v-for="group in detailGroups" :key="group.title" class="business-form-card business-detail">
        <h2>{{ group.title }}</h2>
        <dl>
          <template v-for="field in group.fields" :key="field[0]">
            <dt>{{ field[0] }}</dt>
            <dd>{{ field[1] ?? '—' }}</dd>
          </template>
        </dl>
      </section>
      <section v-if="Object.keys(detail.customData || {}).length" class="business-form-card business-detail">
        <h2>扩展信息</h2>
        <dl>
          <template v-for="(value, key) in detail.customData" :key="key">
            <dt>{{ key }}</dt>
            <dd>{{ value }}</dd>
          </template>
        </dl>
      </section>
    </section>
  </main>
</template>
<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { computed, onMounted, ref, watch, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import { showSuccessToast } from 'vant'
import {
  ProjectBaseApi,
  type ProjectBaseVO,
  type ProjectBaseSaveReqVO
} from '@/api/mobileProjectBusiness'
import { hasStoredPermission as can } from '@/utils/permissions'
import CustomFieldsEditor from './components/CustomFieldsEditor.vue'
import { formatDisplayDate } from '@/utils/dateDisplay'
import './business.css'
import StatusCountCards from '@/components/StatusCountCards.vue'
const searchedKeyword = ref(''), statusRefresh = ref(0)
const router = useRouter(),
  rows = ref<ProjectBaseVO[]>([]),
  total = ref(0),
  pageNo = ref(1),
  keyword = ref(''),
  loading = ref(false),
  error = ref('')
const formVisible = ref(false),
  detailVisible = ref(false),
  saving = ref(false),
  formError = ref(''),
  detail = ref<ProjectBaseVO>()
const blank = (): ProjectBaseSaveReqVO => ({
  projectName: '',
  projectType: 'REPAIR',
  productQty: '1',
  productUnit: '台',
  status: 'opened',
  customData: {}
})
const form = ref(blank()),
  required = [{ required: true, message: '请填写此项' }]
const projectStatusLabels: Record<string, string> = {
      opened: '已开单',
      technical_preparing: '技术准备中',
      technical_confirmed: '技术已确认',
      pending_dispatch: '待分派',
      dispatched: '已分派',
      producing: '生产中',
      pending_acceptance: '待验收',
      reworking: '返修中',
      pending_inbound: '待入库',
      partial_inbound: '部分入库',
      pending_outbound: '待发货',
      partial_outbound: '部分发货',
      delivered: '已发货',
      warranty: '售后/质保中',
      completed: '已完成',
      cancelled: '已取消',
      voided: '已作废'
    }
const projectStates = Object.entries(projectStatusLabels).map(([value, label]) => ({ value, label }))
const statusLabel = (s: string) => projectStatusLabels[s] || '未知状态'
async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await ProjectBaseApi.getProjectPage({
      pageNo: pageNo.value,
      pageSize: 10,
      keyword: searchedKeyword.value || undefined
    })
    rows.value = data.list
    total.value = data.total
  } catch (e) {
    error.value = e instanceof Error ? e.message : '项目加载失败'
  } finally {
    loading.value = false
  }
}
function search() {
  searchedKeyword.value = keyword.value
  pageNo.value = 1
  void load()
}
async function edit(id?: string) {
  if (!can(id ? 'project:base:update' : 'project:base:create')) return
  formError.value = ''
  try {
    form.value = blank()
    if (id) {
      const record = await ProjectBaseApi.getProject(id)
      form.value = {
        id: record.id,
        projectName: record.projectName,
        projectType: record.projectType || 'REPAIR',
        customerName: record.customerName,
        productName: record.productName,
        specModel: record.specModel,
        productQty: String(record.productQty),
        productUnit: record.productUnit,
        status: 'opened',
        contractAmount: record.contractAmount == null ? undefined : String(record.contractAmount),
        startDate: formatDisplayDate(record.startDate, '') || undefined,
        planFinishDate: formatDisplayDate(record.planFinishDate, '') || undefined,
        customData: record.customData || {},
        remark: record.remark
      }
    }
    formVisible.value = true
  } catch (e) {
    error.value = e instanceof Error ? e.message : '项目读取失败'
  }
}
async function showDetail(id: string) {
  try {
    detail.value = await ProjectBaseApi.getProject(id)
    detailVisible.value = true
  } catch (e) {
    error.value = e instanceof Error ? e.message : '详情读取失败'
  }
}
async function save() {
  if (saving.value || !can(form.value.id ? 'project:base:update' : 'project:base:create')) return
  saving.value = true
  formError.value = ''
  try {
    const data = {
      ...form.value,
      contractAmount: form.value.contractAmount || undefined,
      startDate: form.value.startDate || undefined,
      planFinishDate: form.value.planFinishDate || undefined
    }
    if (data.id) await ProjectBaseApi.updateProject({ ...data, id: data.id })
    else await ProjectBaseApi.createProject(data)
    showSuccessToast('项目已保存')
    statusRefresh.value++
    formVisible.value = false
    await load()
  } catch (e) {
    formError.value = e instanceof Error ? e.message : '保存失败'
  } finally {
    saving.value = false
  }
}
const detailFields = computed(() => {
  const d = detail.value
  if (!d) return []
  return [
    ['项目编号', d.projectCode],
    ['项目类型', d.projectType === 'PROCESS' ? '制作' : '维修'],
    ['客户', d.customerName],
    ['产品', d.productName],
    ['型号', d.specModel],
    ['数量', `${formatDisplayNumber(d.productQty)} ${d.productUnit || ''}`],
    ['验收合格', formatDisplayNumber(d.acceptedQualifiedQty)],
    ['验收进度', `${formatDisplayNumber(d.acceptanceProgressPercent)}%`],
    ['状态', statusLabel(d.status)],
    ['负责人', d.ownerUserName],
    ['部门', d.ownerDeptName],
    ['合同金额', formatDisplayNumber(d.contractAmount)],
    ['已收金额', formatDisplayNumber(d.receivedAmount)],
    ['总成本', formatDisplayNumber(d.totalCostAmount)],
    ['回款利润', formatDisplayNumber(d.profitAmount)],
    ['回款利润率', d.profitRate == null || d.profitRate === '' ? '—' : `${formatDisplayNumber(d.profitRate, '—', 2)}%`],
    ['累计工时', formatDisplayNumber(d.totalWorkHours)],
    ['开工日期', formatDisplayDate(d.startDate)],
    ['计划完工', formatDisplayDate(d.planFinishDate)],
    ['完工日期', formatDisplayDate(d.finishDate)],
    ['备注', d.remark]
  ]
})
let listScrollTop = 0
const detailGroups = computed(() => [
  { title: '项目与产品', fields: detailFields.value.slice(0, 9) },
  { title: '责任分配', fields: detailFields.value.slice(9, 11) },
  { title: '经营信息', fields: detailFields.value.slice(11, 17) },
  { title: '计划与备注', fields: detailFields.value.slice(17) }
])
watch(
  () => formVisible.value || detailVisible.value,
  async (showForm) => {
    if (showForm) listScrollTop = window.scrollY
    await nextTick()
    window.scrollTo({ top: showForm ? 0 : listScrollTop, behavior: 'instant' })
  }
)
onMounted(load)
</script>
