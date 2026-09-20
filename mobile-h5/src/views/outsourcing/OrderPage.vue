<template>
  <OutsourcingLayout
    title="外协订单"
    description="按项目、供应商和状态查找订单，核对明细后处理外协业务。"
    :editing="editorVisible"
    :viewing="!!detail"
    detail-title="订单详情"
    @back="detail = undefined; editorVisible = false"
  >
    <template #header>
      <van-button
        v-if="permitted('order', 'create')"
        type="primary"
        block
        @click="create"
      >
        新增外协订单
      </van-button>
    </template>
    <div v-show="!editorVisible && !detail">
      <OutsourcingList
        v-model:keyword="keyword"
        v-model:status="status"
        :statuses="[
          'DRAFT',
          'RELEASED',
          'IN_PROGRESS',
          'PARTIALLY_RECEIVED',
          'PENDING_RECONCILIATION',
          'RECONCILED',
          'CANCELLED',
        ]"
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
            v-model="vendorId"
            label="供应商"
            :load="allVendorOptions"
          />
          <label class="outsourcing-select">
            <span>外协类型</span>
            <select v-model="orderType">
              <option value="">全部类型</option>
              <option value="PROCESSING">加工</option>
              <option value="REPAIR">返修</option>
            </select>
          </label>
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
            <h2>{{ row.orderNo }}</h2>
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
              <dt>供应商</dt>
              <dd>{{ row.vendorNameSnapshot }}</dd>
            </div>
            <div>
              <dt>外协类型</dt>
              <dd>{{ row.orderType === 'REPAIR' ? '返修' : '加工' }}</dd>
            </div>
          </dl>
          <div class="outsourcing-actions">
            <van-button size="small" @click="open(row.id)">详情</van-button>
            <template v-if="row.status === 'DRAFT'">
              <van-button
                v-if="permitted('order', 'update')"
                size="small"
                @click="open(row.id, true)"
              >
                编辑
              </van-button>
              <OutsourcingAction
                :subject="row.orderNo"
                domain="order"
                action="release"
                label="发布"
                :run="(reason, id) => api.releaseOrder(row.id, reason, id)"
                @success="load"
              />
              <OutsourcingAction
                :subject="row.orderNo"
                domain="order"
                action="delete"
                label="删除"
                :run="(reason, id) => api.deleteOrder(row.id, reason, id)"
                @success="load"
              />
            </template>
            <OutsourcingAction
              :subject="row.orderNo"
              v-if="['DRAFT', 'RELEASED'].includes(row.status)"
              domain="order"
              action="cancel"
              label="取消"
              :run="(reason, id) => api.cancelOrder(row.id, reason, id)"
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
        <span>订单详情</span>
        <h1>{{ detail.orderNo }}</h1>
        <p>
          <span class="outsourcing-status">{{ statusNames[detail.status] }}</span>
        </p>
      </header>
      <OutsourcingDetail :record="detail" />
      <van-button block @click="detail = undefined">返回列表</van-button>
    </section>
    <section v-if="editorVisible" class="outsourcing-editor-page">
      <OrderForm
        v-if="editorVisible"
        :record="editing"
        @saved="saved"
        @cancel="editorVisible = false"
      />
    </section>
  </OutsourcingLayout>
</template>
<script setup lang="ts">
import { ref } from 'vue'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import OutsourcingPicker from './OutsourcingPicker.vue'
import { allVendorOptions } from './options'
const projectId = ref(''),
  vendorId = ref(''),
  orderType = ref<'' | 'PROCESSING' | 'REPAIR'>('')
import {
  ProjectOutsourcingOrderApi as api,
  type ProjectOutsourcingOrderStatus,
} from '@/api/mobileOutsourcing'
import OutsourcingLayout from './OutsourcingLayout.vue'
import OutsourcingList from './OutsourcingList.vue'
import OutsourcingDetail from './OutsourcingDetail.vue'
import OutsourcingAction from './OutsourcingAction.vue'
import OrderForm from './OrderForm.vue'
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
  (pageNo, orderNo, status) =>
    api.getOrderPage({
      pageNo,
      pageSize: 20,
      projectId: projectId.value || undefined,
      vendorId: vendorId.value || undefined,
      orderType: orderType.value || undefined,
      orderNo: orderNo || undefined,
      status: (status as ProjectOutsourcingOrderStatus) || undefined,
    }),
  api.getOrder,
)

function changePage(value: number) {
  pageNo.value = value
  void load()
}
function resetFilters() {
  projectId.value = ''
  vendorId.value = ''
  orderType.value = ''
  keyword.value = ''
  status.value = ''
  search()
}
</script>
