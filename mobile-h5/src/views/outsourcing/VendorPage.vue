<template>
  <OutsourcingLayout
    title="外协供应商"
    description="查看供应商资料与联系信息，按当前权限维护业务档案。"
    :editing="editorVisible"
    :viewing="!!detail"
    detail-title="供应商详情"
    @back="detail = undefined; editorVisible = false"
  >
    <template #header>
      <van-button
        v-if="permitted('vendor', 'create')"
        type="primary"
        block
        @click="create"
      >
        新增供应商
      </van-button>
    </template>
    <div v-show="!editorVisible && !detail">
      <OutsourcingList
        v-model:keyword="keyword"
        v-model:status="status"
        :statuses="['ACTIVE', 'DISABLED']"
        :loading="loading"
        :error="error"
        :page-no="pageNo"
        :total="total"
        @search="search"
        @reload="load"
        @page="changePage"
      >
        <template #filters>
          <van-field v-model="vendorCode" label="供应商编码" />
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
            <h2>{{ row.vendorName }}</h2>
            <span class="outsourcing-status">
              {{ statusNames[row.status] }}
            </span>
          </header>
          <dl class="outsourcing-record-facts">
            <div>
              <dt>供应商编码</dt>
              <dd>{{ row.vendorCode }}</dd>
            </div>
            <div>
              <dt>联系人</dt>
              <dd>{{ row.contactName || '未填写' }}</dd>
            </div>
            <div>
              <dt>联系电话</dt>
              <dd>{{ row.contactPhone || '未填写' }}</dd>
            </div>
          </dl>
          <div class="outsourcing-actions">
            <van-button size="small" @click="open(row.id)">详情</van-button>
            <van-button
              v-if="permitted('vendor', 'update')"
              size="small"
              @click="open(row.id, true)"
            >
              编辑
            </van-button>
            <OutsourcingAction
              :subject="row.vendorName"
              v-if="row.status === 'ACTIVE'"
              domain="vendor"
              action="disable"
              permission="update"
              label="停用"
              :run="(reason, id) => api.disableVendor(row.id, reason, id)"
              @success="load"
            />
            <OutsourcingAction
              :subject="row.vendorName"
              domain="vendor"
              action="delete"
              label="删除"
              :run="(reason, id) => api.deleteVendor(row.id, reason, id)"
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
        <span>供应商详情</span>
        <h1>{{ detail.vendorName }}</h1>
        <p>
          <span class="outsourcing-status">{{ statusNames[detail.status] }}</span>
        </p>
      </header>
      <section class="outsourcing-card outsourcing-detail-summary">
        <h2>供应商资料</h2>
        <dl class="outsourcing-facts">
          <dt>编码</dt>
          <dd>{{ detail.vendorCode }}</dd>
          <dt>状态</dt>
          <dd>{{ statusNames[detail.status] }}</dd>
          <dt>联系人</dt>
          <dd>{{ detail.contactName || '—' }}</dd>
          <dt>电话</dt>
          <dd>{{ detail.contactPhone || '—' }}</dd>
          <dt>税号</dt>
          <dd>{{ detail.taxNumber || '—' }}</dd>
          <dt>默认税率</dt>
          <dd>{{ formatDisplayNumber(detail.defaultTaxRate || '0') }}%</dd>
          <dt>备注</dt>
          <dd>{{ detail.remark || '—' }}</dd>
          <dt>创建时间</dt>
          <dd>{{ formatDisplayDateTime(detail.createTime) }}</dd>
        </dl>
      </section>
      <van-button block @click="detail = undefined">返回列表</van-button>
    </section>
    <section v-if="editorVisible" class="outsourcing-editor-page">
      <VendorForm
        v-if="editorVisible"
        :record="editing"
        @saved="saved"
        @cancel="editorVisible = false"
      />
    </section>
  </OutsourcingLayout>
</template>
<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { ref } from 'vue'
const vendorCode = ref('')
import { ProjectOutsourcingVendorApi as api } from '@/api/mobileOutsourcing'
import OutsourcingLayout from './OutsourcingLayout.vue'
import OutsourcingList from './OutsourcingList.vue'
import OutsourcingAction from './OutsourcingAction.vue'
import VendorForm from './VendorForm.vue'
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
  (pageNo, name, status) =>
    api.getVendorPage({
      pageNo,
      pageSize: 20,
      vendorCode: vendorCode.value || undefined,
      name: name || undefined,
      status: (status as 'ACTIVE' | 'DISABLED') || undefined,
    }),
  api.getVendor,
)

function changePage(value: number) {
  pageNo.value = value
  void load()
}
function resetFilters() {
  vendorCode.value = ''
  keyword.value = ''
  status.value = ''
  search()
}
</script>
