<template>
  <OutsourcingLayout
    title="外协对账"
    description="查询外协对账记录，核对费用、损耗和应付金额。"
    :editing="editorVisible"
    :viewing="!!detail"
    detail-title="外协对账详情"
    @back="detail = undefined; editorVisible = false"
  >
    <template #header>
      <van-button
        v-if="permitted('reconciliation', 'create')"
        type="primary"
        block
        @click="create"
      >
        新增外协对账草稿
      </van-button>
    </template>
    <div v-show="!editorVisible && !detail">
      <OutsourcingList
        v-model:keyword="keyword"
        v-model:status="status"
        :statuses="['DRAFT', 'CONFIRMED', 'REVERSED']"
        :loading="loading"
        :error="error"
        :page-no="pageNo"
        :total="total"
        @search="search"
        @reload="load"
        @page="changePage"
      >
        <template #filters>
          <ProjectSelectField v-model="projectId" label="项目" />
          <OutsourcingPicker
            v-model="orderId"
            label="外协订单"
            :load="orderOptions"
          />
        </template>
        <template #filter-actions>
          <van-button @click="resetFilters">重置筛选</van-button>
        </template>
        <article
          v-for="row in rows"
          :key="row.id"
          class="outsourcing-card outsourcing-record-card"
          :data-status="row.status"
        >
          <header class="outsourcing-record-heading">
            <h2>{{ row.reconciliationNo }}</h2>
            <span class="outsourcing-status">
              {{ statusNames[row.status] }}
            </span>
          </header>
          <dl class="outsourcing-record-facts">
            <div>
              <dt>项目</dt>
              <dd>{{ row.projectName || '—' }}</dd>
            </div>
            <div>
              <dt>外协订单</dt>
              <dd>{{ row.orderNo || '—' }}</dd>
            </div>
            <div class="outsourcing-record-wide">
              <dt>创建时间</dt>
              <dd>{{ formatDisplayDateTime(row.createTime) }}</dd>
            </div>
          </dl>
          <div class="outsourcing-actions">
            <van-button size="small" @click="open(row.id)">详情</van-button>
            <template v-if="row.status === 'DRAFT'">
              <van-button
                v-if="permitted('reconciliation', 'update')"
                size="small"
                @click="open(row.id, true)"
              >
                编辑
              </van-button>
              <OutsourcingAction
                :subject="row.reconciliationNo"
                domain="reconciliation"
                action="confirm"
                label="确认"
                :run="
                  (reason, id) => api.confirmReconciliation(row.id, reason, id)
                "
                @success="load"
              />
              <OutsourcingAction
                :subject="row.reconciliationNo"
                domain="reconciliation"
                action="delete"
                label="删除"
                :run="
                  (reason, id) => api.deleteReconciliation(row.id, reason, id)
                "
                @success="load"
              />
            </template>
            <OutsourcingAction
              :subject="row.reconciliationNo"
              v-if="row.status === 'CONFIRMED'"
              domain="reconciliation"
              action="reverse"
              label="冲销"
              :run="
                (reason, id) => api.reverseReconciliation(row.id, reason, id)
              "
              @success="load"
            />
          </div>
        </article>
      </OutsourcingList>
    </div>
    <section
      v-if="detail"
      class="outsourcing-detail-page mobile-business-form-page"
    >
      <header class="outsourcing-heading outsourcing-detail-heading">
        <span>外协对账详情</span>
        <h1>{{ detail.reconciliationNo }}</h1>
        <p>
          <span class="outsourcing-status">{{ statusNames[detail.status] }}</span>
        </p>
      </header>
      <OutsourcingDetail :record="detail" />
      <van-button block @click="detail = undefined">返回列表</van-button>
    </section>
    <section v-if="editorVisible" class="outsourcing-editor-page">
      <ReconciliationForm
        v-if="editorVisible"
        :record="editing"
        @saved="saved"
        @cancel="editorVisible = false"
      />
    </section>
  </OutsourcingLayout>
</template>
<script setup lang="ts">
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { ref } from 'vue'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import OutsourcingPicker from './OutsourcingPicker.vue'
import { orderOptions } from './options'
const projectId = ref(''),
  orderId = ref('')
import {
  ProjectOutsourcingReconciliationApi as api,
  type ProjectOutsourcingDocumentStatus,
} from '@/api/mobileOutsourcing'
import OutsourcingLayout from './OutsourcingLayout.vue'
import OutsourcingList from './OutsourcingList.vue'
import OutsourcingDetail from './OutsourcingDetail.vue'
import OutsourcingAction from './OutsourcingAction.vue'
import ReconciliationForm from './ReconciliationForm.vue'
import {
  useOutsourcingRegister,
  permitted,
  statusNames,
} from './useOutsourcingRegister'
const {
  rows,
  detail,
  pageNo,
  total,
  keyword,
  status,
  loading,
  error,
  editing,
  editorVisible,
  load,
  open,
  create,
  saved,
  search,
} = useOutsourcingRegister(
  (pageNo, reconciliationNo, status) =>
    api.getReconciliationPage({
      pageNo,
      pageSize: 20,
      projectId: projectId.value || undefined,
      orderId: orderId.value || undefined,
      reconciliationNo: reconciliationNo || undefined,
      status: (status as ProjectOutsourcingDocumentStatus) || undefined,
    }),
  api.getReconciliation,
)

function changePage(value: number) {
  pageNo.value = value
  void load()
}
function resetFilters() {
  projectId.value = ''
  orderId.value = ''
  keyword.value = ''
  status.value = ''
  search()
}
</script>
