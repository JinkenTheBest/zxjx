<template>
  <main class="contract-page">
    <header class="contract-hero" aria-labelledby="contract-page-title">
      <div class="contract-hero__copy">
        <p>CONTRACT ARCHIVE</p>
        <div class="contract-hero__title">
          <span aria-hidden="true"><Icon icon="ep:document" :size="25" /></span>
          <div>
            <h1 id="contract-page-title">合同台账</h1>
            <small>维护合同档案、附件与订单关联，所有归集变化均保留操作轨迹。</small>
          </div>
        </div>
      </div>
      <div class="contract-hero__actions">
        <div class="contract-hero__context" aria-label="列表上下文">
          <span>当前范围</span>
          <strong>{{ total }} 份合同</strong>
        </div>
        <el-button :disabled="loading" plain @click="getList">
          <Icon class="mr-5px" icon="ep:refresh" />刷新
        </el-button>
        <el-button
          type="primary"
          v-hasPermi="['project:contract:create']"
          @click="openForm('create')"
        >
          <Icon class="mr-5px" icon="ep:plus" />新增合同
        </el-button>
      </div>
      <div class="contract-hero__trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>

    <section class="contract-metrics" aria-label="合同概览">
      <article v-for="item in contractOverview" :key="item.label">
        <span class="contract-metrics__icon" :class="`contract-metrics__icon--${item.tone}`">
          <Icon :icon="item.icon" :size="21" />
        </span>
        <div>
          <span>{{ item.label }}</span>
          <strong>{{ item.value }}</strong>
          <small>{{ item.note }}</small>
        </div>
      </article>
    </section>

    <ContentWrap class="contract-filter-card">
      <div class="contract-section-heading">
        <div>
          <span>FILTER</span>
          <h2>筛选合同</h2>
        </div>
        <p>按编号、客户和状态定位合同。</p>
      </div>
      <el-form
        ref="queryFormRef"
        class="contract-filter-form -mb-15px"
        :inline="true"
        :model="queryParams"
        label-width="80px"
      >
        <el-form-item label="合同编号" prop="contractNo">
          <el-input
            v-model="queryParams.contractNo"
            class="!w-260px"
            clearable
            placeholder="请输入合同编号"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="客户" prop="customerId">
          <el-select v-model="queryParams.customerId" class="!w-240px" clearable filterable :loading="customerLoading" placeholder="全部客户">
            <el-option v-for="customer in customerOptions" :key="customer.id" :label="customer.customerName" :value="String(customer.id)" />
          </el-select>
        </el-form-item>
        <el-form-item label="合同状态" prop="status">
          <el-select v-model="queryParams.status" class="!w-190px" clearable placeholder="全部状态">
            <el-option label="有效" value="active" />
            <el-option label="已作废" value="voided" />
          </el-select>
        </el-form-item>
        <el-form-item class="contract-filter-form__actions">
          <el-button type="primary" @click="handleQuery">
            <Icon class="mr-5px" icon="ep:search" />搜索
          </el-button>
          <el-button @click="resetQuery">
            <Icon class="mr-5px" icon="ep:refresh" />重置
          </el-button>
        </el-form-item>
      </el-form>
      <div v-if="customerError" class="contract-state" role="alert"><div><strong>客户选项加载失败</strong><p>{{ customerError }}</p></div><el-button :loading="customerLoading" @click="loadCustomers">重新加载客户</el-button></div>
    </ContentWrap>

    <ContentWrap class="contract-data-card" :aria-busy="loading">
      <div class="contract-data-card__header">
        <div>
          <span>CONTRACT LIST</span>
          <h2>合同列表</h2>
          <p>一个合同可归集多个订单；合同维护编号、选填客户、附件、备注、自定义字段和订单关联。</p>
          <p>合同金额按当前可见范围内所属项目金额合计，随项目金额和关联变化更新。</p>
        </div>
        <div class="contract-result-count" aria-label="合同总数">
          <span>共</span><strong>{{ total }}</strong><small>份</small>
        </div>
      </div>
      <div v-if="listError" class="contract-state" role="alert">
        <span aria-hidden="true"><Icon icon="ep:warning" :size="22" /></span>
        <div><strong>合同列表加载失败</strong><p>已有数据保持不变，请重新加载列表。</p></div>
        <el-button plain :disabled="loading" aria-label="重试合同列表" @click="getList">
          {{ loading ? '正在重试' : '重试列表' }}
        </el-button>
      </div>
      <div v-if="actionError" class="contract-state" role="alert">
        <span aria-hidden="true"><Icon icon="ep:circle-close" :size="22" /></span>
        <div><strong>合同作废未完成</strong><p>{{ actionError }}</p></div>
        <el-button plain :disabled="voidLoading" aria-label="重试合同作废" @click="retryVoid">
          {{ voidLoading ? '正在重试' : '重试作废' }}
        </el-button>
      </div>
      <div class="contract-table-shell">
        <el-table
          v-loading="loading"
          class="contract-table"
          :data="list"
        >
          <template #empty>
            <div class="contract-empty-state">
              <Icon icon="ep:document-delete" :size="26" />
              <span>当前条件下暂无合同</span>
            </div>
          </template>
          <el-table-column label="合同编号" min-width="190" prop="contractNo" show-overflow-tooltip>
            <template #default="{ row }"><strong class="contract-number">{{ row.contractNo }}</strong></template>
          </el-table-column>
          <el-table-column label="客户" min-width="180" show-overflow-tooltip><template #default="{ row }">{{ row.customerName || '—' }}</template></el-table-column>
          <el-table-column align="center" label="关联订单数" width="110">
            <template #default="{ row }">{{ row.projectIds?.length ?? 0 }}</template>
          </el-table-column>
          <el-table-column align="right" label="合同金额（元）" min-width="170" show-overflow-tooltip>
            <template #default="{ row }">{{ formatContractAmount(row.contractAmount) }}</template>
          </el-table-column>
          <el-table-column align="center" label="附件" width="80">
            <template #default="{ row }">{{ row.attachmentUrls?.length ?? 0 }}</template>
          </el-table-column>
          <el-table-column align="center" label="状态" prop="status" width="100">
            <template #default="{ row }">
              <el-tag :type="row.status === 'active' ? 'success' : 'info'">
                {{ getContractStatusLabel(row.status) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="备注" min-width="200" prop="remark" show-overflow-tooltip />
          <el-table-column
            align="center"
            label="更新时间"
            prop="updateTime"
            width="180"
            :formatter="(row) => formatDateTime(row.updateTime)"
          />
          <el-table-column align="center" :fixed="list.length > 0 ? 'right' : false" label="操作" width="270">
            <template #default="{ row }">
              <el-button link type="primary" @click="openDetail(row.id)">详情</el-button>
              <template v-if="row.status === 'active'">
                <el-button
                  link
                  type="primary"
                  v-hasPermi="['project:contract:update']"
                  @click="openForm('update', row.id)"
                >编辑</el-button>
                <el-button
                  link
                  type="primary"
                  v-hasPermi="['project:contract:bind']"
                  @click="openBind(row)"
                >归集订单</el-button>
                <el-button
                  link
                  type="danger"
                  v-hasPermi="['project:contract:void']"
                  @click="handleVoid(row)"
                >作废</el-button>
              </template>
            </template>
          </el-table-column>
        </el-table>
      </div>
      <div class="contract-pagination">
        <Pagination
          v-model:limit="queryParams.pageSize"
          v-model:page="queryParams.pageNo"
          :total="total"
          @pagination="getList"
        />
      </div>
    </ContentWrap>

    <Dialog
      v-model="formDialogVisible"
      :before-close="handleFormBeforeClose"
      :close-on-press-escape="!formLoading"
      :title="formTitle"
      width="min(860px, calc(100vw - 32px))"
    >
      <div class="contract-form-intro">
        <div><span>CONTRACT RECORD</span><strong>{{ formTitle }}</strong></div>
        <p>合同编号由业务人员维护；附件与扩展信息会随合同档案一并保存。</p>
      </div>
      <div v-if="formError" class="contract-dialog-error" role="alert">
        <el-alert :closable="false" :title="formError" show-icon type="error" />
        <el-button v-if="formLoadError && editingId" plain type="primary" @click="retryEditLoad">
          重试加载编辑详情
        </el-button>
      </div>
      <el-form
        ref="formRef"
        v-loading="formLoading && Boolean(editingId)"
        class="contract-form"
        :model="formData"
        :rules="formRules"
        label-width="92px"
      >
        <section class="contract-form__section">
          <header><span>01</span><div><h3>合同信息</h3><p>编号必填，保存前请核对业务原件。</p></div></header>
          <el-form-item label="合同编号" prop="contractNo">
            <el-input
              v-model="formData.contractNo"
              data-field="contractNo"
              maxlength="64"
              placeholder="必填，请手动输入合同编号"
            />
          </el-form-item>
          <el-form-item label="客户" prop="customerId">
            <el-select v-model="formData.customerId" clearable filterable :loading="customerLoading" placeholder="请选择客户（选填）">
              <el-option v-for="customer in customerOptions" :key="customer.id" :label="customer.customerName" :value="String(customer.id)" />
            </el-select>
          </el-form-item>
          <el-form-item label="合同附件" prop="attachmentUrls">
            <UploadFile v-model="formData.attachmentUrls" :limit="10" />
          </el-form-item>
        </section>
        <section class="contract-form__section">
          <header><span>02</span><div><h3>扩展信息</h3><p>使用字段名称与字段内容维护扩展信息。</p></div></header>
          <el-form-item
            :error="customFieldsValid ? '' : '请先修正自定义字段'"
            label="自定义字段"
            prop="customData"
          >
            <CustomFieldsEditor v-model="formData.customData" v-model:valid="customFieldsValid" />
          </el-form-item>
          <el-form-item label="备注" prop="remark">
            <el-input
              v-model="formData.remark"
              :maxlength="500"
              :rows="3"
              placeholder="填写合同补充说明"
              show-word-limit
              type="textarea"
            />
          </el-form-item>
        </section>
      </el-form>
      <template #footer>
        <div class="contract-form-footer">
          <span>保存失败时保留当前填写内容，可直接重试。</span>
          <div>
            <el-button :disabled="formLoading" @click="closeFormDialog">取消</el-button>
            <el-button :disabled="formLoading" :loading="formLoading" type="primary" @click="submitForm">保存</el-button>
          </div>
        </div>
      </template>
    </Dialog>

    <Dialog
      v-model="detailDialogVisible"
      title="合同详情"
      width="min(1080px, calc(100vw - 32px))"
      @closed="clearDetail"
    >
      <div v-loading="detailLoading" class="contract-detail">
        <div v-if="detailError" class="contract-state" role="alert">
          <span aria-hidden="true"><Icon icon="ep:warning" :size="22" /></span>
          <div><strong>合同详情加载失败</strong><p>已有详情保持不变，请重试。</p></div>
          <el-button
            plain
            :disabled="detailLoading"
            aria-label="重试合同详情"
            @click="loadDetail(detailId!)"
          >{{ detailLoading ? '正在重试' : '重试详情' }}</el-button>
        </div>
        <template v-if="detailContract">
          <section class="contract-detail__hero">
            <div>
              <span>CONTRACT DETAIL</span>
              <h2>{{ detailContract.contractNo }}</h2>
            </div>
            <el-tag :type="detailContract.status === 'active' ? 'success' : 'info'" size="large">
              {{ getContractStatusLabel(detailContract.status) }}
            </el-tag>
          </section>
          <section class="contract-detail__summary" aria-label="合同摘要">
            <article><span>当前状态</span><strong>{{ getContractStatusLabel(detailContract.status) }}</strong><small>合同档案状态</small></article>
            <article><span>关联订单数</span><strong>{{ detailProjectRows.length }} 单</strong><small>当前可见范围</small></article>
            <article><span>合同附件</span><strong>{{ detailContract.attachmentUrls?.length ?? 0 }}</strong><small>已保存文件</small></article>
            <article><span>最近更新</span><strong class="contract-detail__date">{{ formatDateTime(detailContract.updateTime) }}</strong><small>最后修改时间</small></article>
          </section>
          <div class="contract-detail__layout">
            <div class="contract-detail__main">
              <section class="contract-detail__section">
                <header><Icon icon="ep:document" /><h3>合同基础信息</h3></header>
                <dl class="contract-detail-grid">
                  <div><dt>合同编号</dt><dd>{{ detailContract.contractNo }}</dd></div>
                  <div><dt>客户</dt><dd>{{ detailContract.customerName || '未选择' }}</dd></div>
                  <div><dt>合同金额（元）</dt><dd>{{ formatContractAmount(detailContract.contractAmount) }}</dd></div>
                  <div><dt>创建时间</dt><dd>{{ formatDateTime(detailContract.createTime) }}</dd></div>
                  <div><dt>更新时间</dt><dd>{{ formatDateTime(detailContract.updateTime) }}</dd></div>
                  <div class="contract-detail-grid__wide"><dt>金额口径</dt><dd>当前可见范围内所属项目金额合计，随项目金额和关联变化更新。</dd></div>
                  <div class="contract-detail-grid__wide"><dt>备注</dt><dd>{{ detailContract.remark || '-' }}</dd></div>
                </dl>
              </section>
              <section class="contract-detail__section">
                <header><Icon icon="ep:paperclip" /><h3>合同附件</h3><span>{{ detailContract.attachmentUrls?.length ?? 0 }} 个</span></header>
                <div v-if="detailContract.attachmentUrls?.length" class="contract-attachments">
                  <el-link
                    v-for="(url, index) in detailContract.attachmentUrls"
                    :key="`${url}-${index}`"
                    :href="url"
                    target="_blank"
                    type="primary"
                  ><Icon icon="ep:document" />附件 {{ index + 1 }}</el-link>
                </div>
                <p v-else class="contract-detail__empty-copy">当前合同没有附件。</p>
              </section>
              <section class="contract-detail__section">
                <header><Icon icon="ep:collection-tag" /><h3>自定义字段</h3></header>
                <div
                  v-if="Object.keys(detailContract.customData || {}).length"
                  class="contract-custom-fields--readonly"
                  inert
                >
                  <CustomFieldsEditor :model-value="detailContract.customData || {}" readonly />
                </div>
                <p v-else class="contract-detail__empty-copy">当前合同没有自定义字段。</p>
              </section>
              <section class="contract-detail__section">
                <header><Icon icon="ep:clock" /><h3>操作记录</h3></header>
                <ProjectOperationLogPanel :scope="{ type: 'contract', contractId: detailContract.id }" />
              </section>
            </div>
            <aside class="contract-detail__orders" aria-labelledby="contract-orders-title">
              <header>
                <div><span>ORDER LINKS</span><h3 id="contract-orders-title">关联订单</h3></div>
                <el-button
                  v-if="detailContract.status === 'active'"
                  plain
                  size="small"
                  type="primary"
                  v-hasPermi="['project:contract:bind']"
                  @click="openBind(detailContract)"
                >归集订单</el-button>
              </header>
              <el-table :data="detailProjectRows" empty-text="当前合同未关联订单" size="small">
                <el-table-column label="项目名称" min-width="150" prop="projectName" />
                <el-table-column align="right" label="操作" width="150">
                  <template #default="{ row }">
                    <el-button link type="primary" @click="openProject(row.projectId)">查看</el-button>
                    <el-dropdown trigger="click">
                      <el-button link type="primary">更多<Icon class="ml-3px" icon="ep:arrow-down" /></el-button>
                      <template #dropdown>
                        <el-dropdown-menu>
                          <el-dropdown-item
                            v-hasPermi="['project:contract:unbind']"
                            @click="openAssociation('unbind', row.projectId)"
                          >移出当前合同</el-dropdown-item>
                          <el-dropdown-item
                            v-hasPermi="['project:contract:transfer']"
                            @click="openAssociation('transfer', row.projectId)"
                          >转移到其他合同</el-dropdown-item>
                        </el-dropdown-menu>
                      </template>
                    </el-dropdown>
                  </template>
                </el-table-column>
              </el-table>
            </aside>
          </div>
        </template>
      </div>
      <template #footer>
        <div class="contract-detail-footer">
          <span>订单关联变更需要填写原因并再次确认。</span>
          <div>
            <el-button
              v-if="detailContract?.status === 'active'"
              v-hasPermi="['project:contract:update']"
              @click="openEditFromDetail"
            >编辑合同</el-button>
            <el-button type="primary" @click="detailDialogVisible = false">关闭</el-button>
          </div>
        </div>
      </template>
    </Dialog>

    <Dialog v-model="bindDialogVisible" title="归集订单到合同" width="min(560px, calc(100vw - 32px))" :before-close="closeBindDialog">
      <div class="contract-association-dialog">
        <el-alert v-if="associationError" :closable="false" :title="associationError" show-icon type="error" />
        <div class="contract-association-dialog__hint"><Icon icon="ep:link" /><span>归集后，订单会出现在目标合同的关联清单中。</span></div>
        <el-form label-width="105px">
          <el-form-item label="目标合同"><el-input :model-value="bindTarget?.contractNo" disabled /></el-form-item>
          <el-form-item label="项目/订单" required>
            <ProjectSelect
              v-model="bindProjectIds"
              multiple
              :disabled="associationLoading"
              class="!w-100%"
              data-field="bindProjectIds"
              placeholder="可搜索并选择多个项目/订单"
            />
          </el-form-item>
        </el-form>
        <small class="contract-field-help">已选择 {{ bindProjectIds.length }} 个订单；确认后逐项归集，失败项会保留供重试。</small>
      </div>
      <template #footer>
        <el-button :disabled="associationLoading" @click="bindDialogVisible = false">取消</el-button>
        <el-button :disabled="associationLoading" :loading="associationLoading" type="primary" @click="submitBind">确认归集</el-button>
      </template>
    </Dialog>

    <Dialog
      v-model="associationDialogVisible"
      :title="associationMode === 'unbind' ? '移出订单' : '转移订单'"
      width="min(560px, calc(100vw - 32px))"
    >
      <div class="contract-association-dialog">
        <el-alert v-if="associationError" :closable="false" :title="associationError" show-icon type="error" />
        <div class="contract-association-dialog__hint contract-association-dialog__hint--warning">
          <Icon icon="ep:warning" /><span>此操作会改变订单的合同关联，请核对对象并填写真实原因。</span>
        </div>
        <el-form label-width="110px">
          <el-form-item label="项目名称"><el-input :model-value="detailContract?.projectNames?.[associationProjectId || ''] || '项目名称不可用'" disabled /></el-form-item>
          <el-form-item v-if="associationMode === 'transfer'" label="目标合同 ID" required>
            <el-input v-model="targetContractId" class="!w-100%" data-field="targetContractId" inputmode="numeric" maxlength="19" />
            <small class="contract-field-help">目标合同必须处于有效状态。</small>
          </el-form-item>
          <el-form-item label="变更原因" required>
            <el-input
              v-model="reason"
              :maxlength="500"
              :rows="4"
              placeholder="请输入本次关联变更原因"
              show-word-limit
              type="textarea"
            />
          </el-form-item>
        </el-form>
      </div>
      <template #footer>
        <el-button :disabled="associationLoading" @click="associationDialogVisible = false">取消</el-button>
        <el-button :disabled="associationLoading" :loading="associationLoading" type="primary" @click="submitAssociation">确认</el-button>
      </template>
    </Dialog>
  </main>
</template>

<script lang="ts" setup>
import { ProjectCustomerApi, type ProjectCustomerSimpleVO } from '@/api/project/customer'
import { ProjectBaseApi } from '@/api/project/base'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import type { FormInstance, FormRules } from 'element-plus'
import { useRouter } from 'vue-router'
import {
  ProjectContractApi,
  type ProjectContractPageReqVO,
  type ProjectContractSaveReqVO,
  type ProjectContractVO
} from '@/api/project/contract'
import { confirmProjectAction } from '@/views/project/shared/confirmProjectAction.mjs'
import { formatCostAmount } from '@/views/project/costApply/costApplyActions.mjs'
import ProjectOperationLogPanel from '@/views/project/shared/ProjectOperationLogPanel.vue'

defineOptions({ name: 'ProjectContract' })

const getContractStatusLabel = (status: unknown) => status === 'active' ? '有效' : status === 'voided' ? '已作废' : status == null || status === '' ? '—' : '未知状态'
const formatDateTime = (value: unknown) => formatDisplayDateTime(value, value == null || value === '' ? '—' : '日期异常')
const formatContractAmount = (value: ProjectContractVO['contractAmount']) =>
  value == null || value === '' ? '—' : formatCostAmount(String(value))

type ContractFormData = Omit<ProjectContractSaveReqVO, 'attachmentUrls' | 'customData'> & {
  attachmentUrls: string[]
  customData: Record<string, unknown>
}

const message = useMessage()
const router = useRouter()
const PROJECT_BASE_COMPONENT_PATH = '/src/views/project/base/index.vue'
const projectPageModules = import.meta.glob('/src/views/project/**/index.vue')
const MAX_LONG = '9223372036854775807'
const normalizeLongId = (value: unknown) => {
  const normalized = String(value ?? '').trim()
  if (!/^\d+$/.test(normalized)) return undefined
  const canonical = normalized.replace(/^0+/, '')
  if (!canonical || canonical.length > MAX_LONG.length || (canonical.length === MAX_LONG.length && canonical > MAX_LONG)) return undefined
  return canonical
}
const loading = ref(false)
const listError = ref(false)
const actionError = ref('')
const total = ref(0)
const list = ref<ProjectContractVO[]>([])
const contractOverview = computed(() => [
  {
    label: '合同总数',
    value: total.value,
    note: '当前筛选范围',
    icon: 'ep:document',
    tone: 'gold'
  },
  {
    label: '有效合同',
    value: list.value.filter((item) => item.status === 'active').length,
    note: '当前页数据',
    icon: 'ep:circle-check',
    tone: 'green'
  },
  {
    label: '关联订单',
    value: list.value.reduce((count, item) => count + (item.projectIds?.length ?? 0), 0),
    note: '当前页可见关联',
    icon: 'ep:link',
    tone: 'blue'
  },
  {
    label: '合同附件',
    value: list.value.reduce((count, item) => count + (item.attachmentUrls?.length ?? 0), 0),
    note: '当前页已保存文件',
    icon: 'ep:paperclip',
    tone: 'slate'
  }
])
const customerOptions = ref<ProjectCustomerSimpleVO[]>([])
const customerLoading = ref(false)
const customerError = ref('')
const loadCustomers = async () => {
  customerLoading.value = true
  customerError.value = ''
  try { customerOptions.value = await ProjectCustomerApi.getCustomerSimpleList() }
  catch (cause) {
    console.error('合同客户选择加载失败：', cause)
    customerError.value = '客户列表读取失败，请重新加载'
  } finally { customerLoading.value = false }
}
const queryFormRef = ref<FormInstance>()
const queryParams = reactive<ProjectContractPageReqVO>({
  pageNo: 1,
  pageSize: 10,
  contractNo: undefined,
  customerId: undefined,
  status: undefined
})

const getList = async () => {
  if (loading.value) return
  loading.value = true
  listError.value = false
  try {
    const data = await ProjectContractApi.getContractPage(queryParams)
    list.value = data.list
    total.value = data.total
  } catch {
    listError.value = true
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
  handleQuery()
}

const confirmAction = (content: string) =>
  confirmProjectAction((messageContent) => message.confirm(messageContent), content)

const formDialogVisible = ref(false)
const formLoading = ref(false)
const formError = ref('')
const formLoadError = ref(false)
const editingId = ref<string>()
const formRef = ref<FormInstance>()
const customFieldsValid = ref(true)
const formData = reactive<ContractFormData>({
  contractNo: '',
  customerId: undefined,
  attachmentUrls: [],
  customData: {},
  remark: ''
})
const formRules = reactive<FormRules>({
  contractNo: [{ required: true, message: '请输入合同编号', trigger: 'blur' }]
})
const formTitle = computed(() => (editingId.value ? '编辑合同' : '新增合同'))

const resetFormData = () => {
  Object.assign(formData, { contractNo: '', customerId: undefined, attachmentUrls: [], customData: {}, remark: '' })
  customFieldsValid.value = true
  formError.value = ''
  formLoadError.value = false
}

let formRequestId = 0
const openForm = async (mode: 'create' | 'update', id?: string) => {
  const requestId = ++formRequestId
  resetFormData()
  editingId.value = mode === 'update' ? id : undefined
  formDialogVisible.value = true
  formLoading.value = !!editingId.value
  try {
    if (editingId.value) {
      const contract = await ProjectContractApi.getContract(editingId.value)
      if (requestId !== formRequestId) return
      Object.assign(formData, {
        contractNo: contract.contractNo,
        customerId: contract.customerId == null ? undefined : String(contract.customerId),
        attachmentUrls: [...(contract.attachmentUrls ?? [])],
        customData: contract.customData ? { ...contract.customData } : {},
        remark: contract.remark ?? ''
      })
    }
    await nextTick()
    formRef.value?.clearValidate()
  } catch (error) {
    if (requestId !== formRequestId) return
    formError.value = error instanceof Error ? error.message : '合同详情加载失败，请重试'
    formLoadError.value = true
  } finally {
    if (requestId === formRequestId) formLoading.value = false
  }
}

const retryEditLoad = () => {
  if (!editingId.value || formLoading.value) return
  void openForm('update', editingId.value)
}

const handleFormBeforeClose = (done: () => void) => {
  if (formLoading.value) return
  done()
}

const closeFormDialog = () => {
  if (formLoading.value) return
  formDialogVisible.value = false
}

const submitForm = async () => {
  if (formLoading.value) return
  formLoading.value = true
  formError.value = ''
  formLoadError.value = false
  try {
    await formRef.value?.validate()
    formData.contractNo = formData.contractNo.trim()
    if (!formData.contractNo) {
      message.warning('合同编号不能为空')
      return
    }
    if (!customFieldsValid.value) {
      message.warning('请先修正自定义字段')
      return
    }
    const payload: ProjectContractSaveReqVO = {
      contractNo: formData.contractNo,
      customerId: formData.customerId || null,
      attachmentUrls: [...(formData.attachmentUrls ?? [])],
      ...(Object.keys(formData.customData).length
        ? { customData: { ...formData.customData } }
        : {}),
      remark: formData.remark?.trim()
    }
    if (editingId.value) {
      await ProjectContractApi.updateContract(editingId.value, payload)
      message.success('合同已更新')
    } else {
      await ProjectContractApi.createContract(payload)
      message.success('合同已创建')
    }
    formDialogVisible.value = false
    await getList()
  } catch (error) {
    formError.value = error instanceof Error ? error.message : '合同保存失败，请重试'
  } finally {
    formLoading.value = false
  }
}

const detailDialogVisible = ref(false)
const detailLoading = ref(false)
const detailError = ref(false)
const detailId = ref<string>()
const detailContract = ref<ProjectContractVO>()
let detailRequestId = 0
const detailProjectRows = computed(() =>
  (detailContract.value?.projectIds ?? []).map((projectId) => ({ projectId, projectName: detailContract.value?.projectNames?.[projectId] || '项目名称不可用' }))
)

const loadDetail = async (id: string) => {
  const requestId = ++detailRequestId
  detailLoading.value = true
  detailId.value = id
  detailError.value = false
  if (detailContract.value?.id !== id) detailContract.value = undefined
  try {
    const contract = await ProjectContractApi.getContract(id)
    if (requestId !== detailRequestId) return
    detailContract.value = contract
  } catch {
    if (requestId !== detailRequestId) return
    detailError.value = true
  } finally {
    if (requestId === detailRequestId) detailLoading.value = false
  }
}

const openDetail = async (id: string) => {
  detailDialogVisible.value = true
  await loadDetail(id)
}

const clearDetail = () => {
  detailRequestId += 1
  detailLoading.value = false
  detailId.value = undefined
  detailContract.value = undefined
  detailError.value = false
}

const openEditFromDetail = () => {
  const id = detailContract.value?.id
  if (!id) return
  detailDialogVisible.value = false
  void openForm('update', id)
}

const openProject = (projectId: string) => {
  if (!projectPageModules[PROJECT_BASE_COMPONENT_PATH]) {
    message.warning('订单档案页面尚未部署，待原路线项目档案页面完成后可查看')
    return
  }
  void router.push({ path: '/project/base', query: { projectId: String(projectId) } })
}

const voidLoading = ref(false)
const voidTarget = ref<ProjectContractVO>()
const handleVoid = async (contract: ProjectContractVO) => {
  if (voidLoading.value) return
  voidTarget.value = contract
  voidLoading.value = true
  actionError.value = ''
  try {
    const confirmed = await confirmAction(
      `确认作废合同 ${contract.contractNo} 吗？作废后不能再归集订单。`
    )
    if (!confirmed) return

    await ProjectContractApi.voidContract(contract.id)
    message.success('合同已作废')
    actionError.value = ''
    if (detailContract.value?.id === contract.id) await loadDetail(contract.id)
    await getList()
  } catch (error) {
    actionError.value = error instanceof Error ? error.message : '合同作废失败，请重试'
  } finally {
    voidLoading.value = false
  }
}

const retryVoid = () => {
  if (voidTarget.value) void handleVoid(voidTarget.value)
}

const bindDialogVisible = ref(false)
const bindTarget = ref<ProjectContractVO>()
const bindProjectIds = ref<string[]>([])
const associationLoading = ref(false)
const associationError = ref('')

const openBind = (contract: ProjectContractVO) => {
  if (associationLoading.value) return
  bindTarget.value = contract
  bindProjectIds.value = []
  associationError.value = ''
  bindDialogVisible.value = true
}
const closeBindDialog = (done: () => void) => { if (!associationLoading.value) done() }

const submitBind = async () => {
  if (associationLoading.value) return
  const projectIds = [...new Set(bindProjectIds.value.map((id) => normalizeLongId(id)))]
  if (!bindTarget.value || !projectIds.length || projectIds.some((id) => !id)) {
    message.warning('请选择需要归集的项目/订单')
    return
  }
  const target = bindTarget.value
  associationLoading.value = true
  associationError.value = ''
  try {
    const projects = await Promise.allSettled(projectIds.map((id) => ProjectBaseApi.getProject(id!)))
    const names = projects.map((result, index) => result.status === 'fulfilled' && result.value.projectName?.trim()
      ? result.value.projectName : `项目 ${projectIds[index]}（资料读取失败）`)
    const confirmed = await confirmAction(
      `确认将 ${projects.length} 个订单（${names.join('、')}）归集到合同 ${target.contractNo} 吗？读取失败的订单将保留供重试。`
    )
    if (!confirmed) return

    const failures: string[] = []
    const failedIds: string[] = []
    for (let index = 0; index < projectIds.length; index++) {
      const projectId = projectIds[index]!
      try {
        const project = projects[index]
        if (project.status === 'rejected') throw project.reason
        if (!project.value.projectName?.trim()) throw new Error('项目名称加载失败，请刷新后重试')
        await ProjectContractApi.bindContract({ contractId: target.id, projectId })
      } catch (error) {
        failedIds.push(projectId)
        failures.push(`${names[index]}：${error instanceof Error ? error.message : '归集失败，请重试'}`)
      }
    }
    bindProjectIds.value = failedIds
    if (failures.length) {
      associationError.value = `归集结果：成功 ${projectIds.length - failedIds.length} 个，失败 ${failedIds.length} 个。${failures.join('；')}`
    } else {
      message.success(`已归集 ${projectIds.length} 个订单`)
      bindDialogVisible.value = false
    }
    if (detailContract.value?.id === target.id) await loadDetail(target.id)
    await getList()
  } catch (error) {
    associationError.value = [associationError.value, error instanceof Error ? error.message : '合同归集失败，请重试'].filter(Boolean).join('；')
  } finally {
    associationLoading.value = false
  }
}

const associationDialogVisible = ref(false)
const associationMode = ref<'unbind' | 'transfer'>('unbind')
const associationProjectId = ref<string>()
const targetContractId = ref<string>()
const reason = ref('')

const openAssociation = (mode: 'unbind' | 'transfer', projectId: string) => {
  associationMode.value = mode
  associationProjectId.value = projectId
  targetContractId.value = undefined
  reason.value = ''
  associationError.value = ''
  associationDialogVisible.value = true
}

const submitAssociation = async () => {
  if (associationLoading.value) return
  const normalizedReason = reason.value.trim()
  if (!normalizedReason) {
    message.warning('变更原因不能为空')
    return
  }
  const projectId = normalizeLongId(associationProjectId.value)
  if (!projectId || !detailContract.value) {
    associationError.value = '未选择需要变更合同关联的订单'
    return
  }
  const targetId = associationMode.value === 'transfer' ? normalizeLongId(targetContractId.value) : undefined
  if (associationMode.value === 'transfer' && !targetId) {
    message.warning('请输入目标合同 ID')
    return
  }
  associationProjectId.value = projectId
  targetContractId.value = targetId
  associationLoading.value = true
  associationError.value = ''
  try {
    const projectName = detailContract.value.projectNames?.[projectId]
    if (!projectName?.trim()) throw new Error('项目名称不可用，请刷新后重试')
    const targetContract = targetId ? await ProjectContractApi.getContract(targetId) : undefined
    if (targetId && !targetContract?.contractNo) throw new Error('目标合同编号加载失败，请重试')
    const confirmed = await confirmAction(
      associationMode.value === 'unbind'
        ? `确认将订单「${projectName}」移出当前合同关联吗？移出后该订单将不再关联当前合同。`
        : `确认将订单「${projectName}」转移到目标合同「${targetContract?.contractNo}」 吗？转移后该订单将不再关联当前合同。`
    )
    if (!confirmed) return

    if (associationMode.value === 'unbind') {
      await ProjectContractApi.unbindContract(projectId, normalizedReason)
      message.success('订单已移出合同')
    } else {
      if (!targetId) {
        associationError.value = '请输入目标合同 ID'
        return
      }
      await ProjectContractApi.transferContract({
        projectId,
        targetContractId: targetId,
        reason: normalizedReason
      })
      message.success('订单已转移合同')
    }
    associationDialogVisible.value = false
    await loadDetail(detailContract.value.id)
    await getList()
  } catch (error) {
    associationError.value = error instanceof Error ? error.message : '合同关联变更失败，请重试'
  } finally {
    associationLoading.value = false
  }
}

onMounted(() => { void getList(); void loadCustomers() })
</script>

<style lang="scss" scoped>
.contract-page {
  min-width: 0;
  min-height: 100%;
  padding: 4px 4px 28px;
  color: var(--ui-text);
  background: var(--ui-canvas);
}

.contract-hero {
  position: relative;
  display: flex;
  min-height: 132px;
  align-items: center;
  justify-content: space-between;
  gap: 32px;
  margin-bottom: 16px;
  padding: 22px 24px 26px;
  overflow: hidden;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.contract-hero::before {
  position: absolute;
  inset: 0 auto 0 0;
  width: 4px;
  background: var(--ui-navy-900);
  content: '';
}

.contract-hero__copy > p,
.contract-section-heading span,
.contract-data-card__header > div:first-child > span,
.contract-form-intro span,
.contract-detail__hero > div > span,
.contract-detail__orders > header span {
  margin: 0;
  color: var(--ui-gold-700);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.14em;
}

.contract-hero__title {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-top: 8px;
}

.contract-hero__title > span {
  display: inline-flex;
  width: 48px;
  height: 48px;
  flex: 0 0 48px;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  color: var(--ui-gold-700);
  background: var(--ui-gold-050);
}

.contract-hero h1 {
  margin: 0;
  color: var(--ui-navy-950);
  font-size: 30px;
  line-height: 1.2;
  letter-spacing: -0.025em;
}

.contract-hero__title small {
  display: block;
  max-width: 680px;
  margin-top: 7px;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.7;
}

.contract-hero__actions {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
  gap: 10px;
}

.contract-hero__context {
  display: grid;
  gap: 2px;
  margin-right: 6px;
  padding-right: 16px;
  border-right: 1px solid var(--ui-border);
  text-align: right;
}

.contract-hero__context span {
  color: var(--ui-text-secondary);
  font-size: 11px;
}

.contract-hero__context strong {
  color: var(--ui-navy-800);
  font-size: 14px;
}

.contract-hero__trail {
  position: absolute;
  bottom: 8px;
  left: 24px;
  width: min(420px, 46%);
  height: 1px;
  background: var(--ui-gold-400);
}

.contract-hero__trail i {
  position: absolute;
  bottom: -4px;
  width: 9px;
  height: 9px;
  border: 2px solid var(--ui-gold-400);
  border-radius: 50%;
  background: var(--ui-surface);
}

.contract-hero__trail i:nth-child(1) { left: 0; }
.contract-hero__trail i:nth-child(2) { left: 48%; }
.contract-hero__trail i:nth-child(3) { right: 0; }

.contract-metrics {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.contract-metrics article {
  position: relative;
  display: flex;
  min-width: 0;
  min-height: 108px;
  align-items: center;
  gap: 14px;
  padding: 18px;
  overflow: hidden;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
  transition:
    border-color var(--ui-motion-fast) var(--ui-ease-out),
    box-shadow var(--ui-motion-fast) var(--ui-ease-out),
    transform var(--ui-motion-fast) var(--ui-ease-out);
}

.contract-metrics article::after {
  position: absolute;
  right: 0;
  bottom: 0;
  left: 0;
  height: 2px;
  background: linear-gradient(90deg, var(--ui-gold-400), transparent 72%);
  content: '';
}

.contract-metrics article:hover {
  border-color: #c8d6e7;
  box-shadow: var(--ui-shadow-float);
  transform: translateY(-2px);
}

.contract-metrics__icon {
  display: inline-flex;
  width: 42px;
  height: 42px;
  flex: 0 0 42px;
  align-items: center;
  justify-content: center;
  border-radius: 12px;
}

.contract-metrics__icon--gold { color: var(--ui-gold-700); background: var(--ui-gold-050); }
.contract-metrics__icon--green { color: var(--ui-success); background: #eaf8f2; }
.contract-metrics__icon--blue { color: var(--ui-blue-600); background: #edf5ff; }
.contract-metrics__icon--slate { color: var(--ui-navy-800); background: var(--ui-canvas); }

.contract-metrics article > div {
  display: grid;
  min-width: 0;
  gap: 4px;
}

.contract-metrics article span,
.contract-metrics article small {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.contract-metrics article strong {
  color: var(--ui-navy-950);
  font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif;
  font-size: 27px;
  font-variant-numeric: tabular-nums;
  line-height: 1;
}

.contract-filter-card,
.contract-data-card {
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.contract-data-card {
  overflow: hidden;
}

.contract-section-heading,
.contract-data-card__header {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 20px;
}

.contract-section-heading { margin-bottom: 18px; }

.contract-section-heading h2,
.contract-data-card__header h2 {
  margin: 4px 0 0;
  color: var(--ui-navy-900);
  font-size: 17px;
}

.contract-section-heading p,
.contract-data-card__header p {
  margin: 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.contract-filter-form :deep(.el-form-item) {
  margin-right: 18px;
  margin-bottom: 15px;
}

.contract-filter-form__actions { margin-left: auto; }

.contract-data-card :deep(.el-card__body) { padding: 0; }

.contract-data-card__header {
  min-height: 88px;
  padding: 18px 22px;
  border-bottom: 1px solid var(--ui-border);
}

.contract-result-count {
  display: flex;
  align-items: baseline;
  gap: 5px;
  padding-left: 18px;
  border-left: 1px solid var(--ui-border);
}

.contract-result-count span,
.contract-result-count small {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.contract-result-count strong {
  color: var(--ui-navy-950);
  font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif;
  font-size: 26px;
  font-variant-numeric: tabular-nums;
}

.contract-state {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: center;
  gap: 14px;
  margin: 16px 22px;
  padding: 16px;
  border: 1px solid #efc7c7;
  border-left: 4px solid var(--ui-danger);
  border-radius: var(--ui-radius-md);
  background: #fff8f8;
}

.contract-state > span {
  display: inline-flex;
  width: 42px;
  height: 42px;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  color: var(--ui-danger);
  background: var(--ui-surface);
}

.contract-state strong { color: var(--ui-text); font-size: 14px; }
.contract-state p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }

.contract-table-shell {
  min-width: 0;
  overflow: hidden;
}

.contract-page :deep(.contract-table .el-table__empty-block) {
  min-height: 128px;
  width: 100% !important;
}
.contract-empty-state {
  display: flex;
  min-height: 128px;
  align-items: center;
  justify-content: center;
  gap: 10px;
  color: var(--ui-text-secondary);
}
.contract-page :deep(.contract-table .el-table__header th.el-table__cell) { height: 44px; color: var(--ui-navy-800); font-size: 12px; font-weight: 700; }
.contract-page :deep(.contract-table .el-table__row td.el-table__cell) { height: 48px; font-size: 13px; }
.contract-page :deep(.contract-table .cell) { font-variant-numeric: tabular-nums; }
.contract-number { color: var(--ui-navy-800); font-weight: 700; }

.contract-pagination {
  display: flex;
  min-height: 68px;
  align-items: center;
  justify-content: flex-end;
  gap: 16px;
  padding: 12px 20px;
  border-top: 1px solid var(--ui-border);
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.contract-pagination :deep(.pagination-container) { margin: 0; }

.contract-form-intro {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 18px;
  margin-bottom: 16px;
  padding: 4px 2px 14px;
  border-bottom: 1px solid var(--ui-border);
}

.contract-form-intro strong {
  display: block;
  margin-top: 5px;
  color: var(--ui-navy-950);
  font-size: 18px;
}

.contract-form-intro p {
  max-width: 470px;
  margin: 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
  text-align: right;
}

.contract-dialog-error {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 16px;
}

.contract-dialog-error :deep(.el-alert) { flex: 1; }
.contract-form { display: grid; gap: 16px; }

.contract-form__section,
.contract-detail__section,
.contract-detail__orders {
  padding: 18px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-surface);
}

.contract-form__section > header {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 16px;
}

.contract-form__section > header > span {
  display: inline-flex;
  width: 30px;
  height: 30px;
  flex: 0 0 30px;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  color: var(--ui-gold-700);
  background: var(--ui-gold-050);
  font-family: 'DIN Alternate', sans-serif;
  font-size: 12px;
  font-weight: 700;
}

.contract-form__section h3,
.contract-detail__section h3,
.contract-detail__orders h3 {
  margin: 0;
  color: var(--ui-navy-900);
  font-size: 15px;
}

.contract-form__section header p {
  margin: 4px 0 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.contract-form :deep(.el-form-item) { margin-bottom: 16px; }

.contract-form-footer,
.contract-detail-footer {
  display: flex;
  width: 100%;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.contract-form-footer > span,
.contract-detail-footer > span {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.contract-form-footer > div,
.contract-detail-footer > div { display: flex; gap: 10px; }

.contract-detail { min-height: 180px; color: var(--ui-text); }

.contract-detail__hero {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 14px;
  padding: 18px 20px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: linear-gradient(135deg, var(--ui-gold-050), var(--ui-surface) 58%);
}

.contract-detail__hero h2 {
  margin: 5px 0 3px;
  color: var(--ui-navy-950);
  font-size: 22px;
}

.contract-detail__hero p {
  margin: 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

.contract-detail__summary {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
  margin-bottom: 14px;
}

.contract-detail__summary article {
  display: grid;
  min-height: 92px;
  align-content: center;
  gap: 5px;
  padding: 14px 16px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-surface);
}

.contract-detail__summary article:first-child { border-top: 3px solid var(--ui-gold-600); }
.contract-detail__summary span,
.contract-detail__summary small { color: var(--ui-text-secondary); font-size: 11px; }
.contract-detail__summary strong { color: var(--ui-navy-900); font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-size: 22px; font-variant-numeric: tabular-nums; }
.contract-detail__summary .contract-detail__date { overflow-wrap: anywhere; font-size: 14px; }

.contract-detail__layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 360px;
  gap: 14px;
}

.contract-detail__main { display: grid; min-width: 0; gap: 14px; }

.contract-detail__section > header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 15px;
  color: var(--ui-blue-600);
}

.contract-detail__section > header > span {
  margin-left: auto;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.contract-detail-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 24px;
  margin: 0;
}

.contract-detail-grid > div {
  display: grid;
  grid-template-columns: 96px minmax(0, 1fr);
  gap: 12px;
  padding: 11px 0;
  border-bottom: 1px dashed var(--ui-border);
}

.contract-detail-grid__wide { grid-column: 1 / -1; }
.contract-detail-grid dt,
.contract-detail-grid dd { margin: 0; overflow-wrap: anywhere; }
.contract-detail-grid dt { color: var(--ui-text-secondary); font-size: 12px; }
.contract-detail-grid dd { color: var(--ui-text); font-size: 13px; font-weight: 600; font-variant-numeric: tabular-nums; }

.contract-attachments {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.contract-attachments :deep(.el-link) {
  min-height: 44px;
  justify-content: flex-start;
  gap: 8px;
  padding: 10px 12px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-sm);
  background: var(--ui-canvas);
}

.contract-detail__empty-copy { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.contract-custom-fields--readonly { pointer-events: none; }
.contract-custom-fields--readonly :deep(.custom-field-add),
.contract-custom-fields--readonly :deep(.custom-field-remove) { display: none; }

.contract-detail__orders {
  min-width: 0;
  align-self: start;
  overflow: hidden;
  box-shadow: var(--ui-shadow-card);
}

.contract-detail__orders > header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin: -18px -18px 14px;
  padding: 15px 18px;
  border-bottom: 1px solid var(--ui-border);
  background: var(--ui-canvas);
}

.contract-detail__orders h3 { margin-top: 3px; }
.contract-detail__orders :deep(.el-table__header th.el-table__cell) { color: var(--ui-navy-800); font-size: 12px; }
.contract-detail__orders :deep(.el-table__row td.el-table__cell) { height: 46px; font-size: 12px; }

.contract-association-dialog { display: grid; gap: 16px; }
.contract-association-dialog__hint {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 14px;
  border: 1px solid #bfd7f7;
  border-radius: var(--ui-radius-sm);
  color: var(--ui-blue-600);
  background: #f3f8ff;
  font-size: 12px;
}

.contract-association-dialog__hint--warning {
  border-color: #f1d7a6;
  color: var(--ui-gold-700);
  background: var(--ui-gold-050);
}

.contract-field-help {
  display: block;
  width: 100%;
  margin-top: 6px;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.contract-page :deep(.el-button:focus-visible),
.contract-page :deep(.el-link:focus-visible),
.contract-page :deep(.el-input__wrapper:focus-within),
.contract-page :deep(.el-select__wrapper:focus-within),
.contract-page :deep(.el-textarea__inner:focus) {
  outline: 2px solid var(--ui-gold-400);
  outline-offset: 2px;
}

@media (max-width: 1279px) {
  .contract-page { padding: 0 0 24px; }
  .contract-metrics { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .contract-detail__layout { grid-template-columns: minmax(0, 1fr); }
}

@media (max-width: 960px) {
  .contract-hero,
  .contract-section-heading,
  .contract-data-card__header,
  .contract-pagination,
  .contract-form-intro { align-items: flex-start; flex-direction: column; }
  .contract-hero__actions { width: 100%; flex-wrap: wrap; }
  .contract-hero__context { margin-right: auto; padding-right: 0; border-right: 0; text-align: left; }
  .contract-filter-form__actions { margin-left: 0; }
  .contract-result-count { padding-left: 0; border-left: 0; }
  .contract-form-intro p { text-align: left; }
  .contract-detail__summary { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}

@media (max-width: 767px) {
  .contract-metrics,
  .contract-detail__summary,
  .contract-detail-grid,
  .contract-attachments { grid-template-columns: 1fr; }
  .contract-hero__actions,
  .contract-form-footer,
  .contract-detail-footer { align-items: stretch; flex-direction: column; }
  .contract-detail-grid__wide { grid-column: auto; }
  .contract-detail-grid > div { grid-template-columns: 1fr; gap: 5px; }
  .contract-state { display: flex; align-items: stretch; flex-direction: column; }
  .contract-form-footer > div,
  .contract-detail-footer > div { justify-content: flex-end; }
}

@media (prefers-reduced-motion: reduce) {
  .contract-page *,
  .contract-page *::before,
  .contract-page *::after {
    scroll-behavior: auto !important;
    animation-duration: 0.01ms !important;
    animation-iteration-count: 1 !important;
    transition-duration: 0.01ms !important;
  }

  .contract-metrics article:hover { transform: none; }
}
</style>
