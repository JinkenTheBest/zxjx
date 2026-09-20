<template>
  <main class="page page-with-nav handover-page" data-motion="page-enter">
    <van-nav-bar fixed left-arrow title="工序交接审核" class="process-nav" @click-left="goBack(router)" />

    <section class="screen-intro" aria-labelledby="handover-page-title">
      <span class="context-label">工序交接</span>
      <h1 id="handover-page-title">审核上道工序</h1>
      <p>由下一工序的快照负责人处理待审核记录，已处理记录继续保留为只读历史。</p>
      <ol class="flow-track" aria-label="工序交接审核流程">
        <li><span aria-hidden="true"></span>上道提交</li>
        <li><span aria-hidden="true"></span>下道审核</li>
        <li><span aria-hidden="true"></span>继续或退回</li>
      </ol>
    </section>

    <section v-if="loadError" class="state-card state-error" role="alert">
      <strong>交接审核记录暂时无法加载</strong>
      <p>{{ loadError }}</p>
      <van-button
        class="secondary-action"
        :disabled="loading || submittingId != null"
        :loading="loading"
        @click="loadRecords"
      >重新加载</van-button>
    </section>

    <van-loading v-if="loading && records.length === 0" class="page-loading" color="var(--ui-blue-600)" vertical>
      加载审核记录
    </van-loading>
    <van-empty v-else-if="!loadError && records.length === 0" description="暂无交接审核记录" />

    <section v-if="records.length > 0" class="review-list" aria-live="polite">
      <article v-for="item in records" :key="recordKey(item.id)" class="review-card">
        <div class="review-heading">
          <div class="record-identity">
            <span class="record-label">交接记录</span>
            <h2>项目名称 {{ item.projectName || '名称不可用' }}</h2>
            <p>第 {{ item.reviewRound }} 轮交接审核</p>
          </div>
          <span class="status-pill" :data-tone="statusTone(item.status)">
            {{ statusText(item.status) }}
          </span>
        </div>

        <div class="handover-route" aria-label="交接工序">
          <div>
            <span>上道工序</span>
            <strong>{{ item.previousTaskName || '名称不可用' }}</strong>
          </div>
          <span class="route-line" aria-hidden="true"></span>
          <div>
            <span>下一工序</span>
            <strong>{{ item.nextTaskName || '名称不可用' }}</strong>
          </div>
        </div>

        <dl class="review-facts">
          <div>
            <dt>提交人</dt>
            <dd>{{ item.submittedByName || (item.submittedBy ? '名称不可用' : '-') }}</dd>
          </div>
          <div>
            <dt>提交时间</dt>
            <dd>{{ formatDateTime(item.submittedAt) }}</dd>
          </div>
          <div>
            <dt>{{ item.status === 'pending' ? '待审核人' : '审核人' }}</dt>
            <dd>{{ item.reviewerUserName || (item.reviewerUserId ? '名称不可用' : item.status === 'pending' ? '待确定' : '未记录') }}</dd>
          </div>
          <div v-if="item.status === 'approved' || item.status === 'rejected' || item.reviewedAt">
            <dt>审核时间</dt>
            <dd>{{ formatDateTime(item.reviewedAt) }}</dd>
          </div>
        </dl>

        <p v-if="item.remark" class="review-remark"><strong>交接说明</strong>{{ item.remark }}</p>
        <div v-if="item.attachmentUrls?.length" class="attachment-list">
          <a
            v-for="(url, index) in item.attachmentUrls"
            :key="url"
            :href="url"
            target="_blank"
            rel="noreferrer"
          >查看附件 {{ index + 1 }}</a>
        </div>

        <section v-if="item.status === 'pending'" class="review-actions">
          <div class="action-heading">
            <strong>审核处理</strong>
            <span>驳回时必须说明需要修正的问题</span>
          </div>
          <van-field
            v-model="rejectReasons[recordKey(item.id)]"
            label="驳回原因"
            type="textarea"
            rows="2"
            maxlength="500"
            placeholder="驳回时必填，说明需要修正的问题"
          />
          <div class="action-grid">
            <van-button
              class="ghost-button danger-action"
              block
              :aria-label="`驳回工序交接（项目 ${item.projectName || '名称不可用'}，${item.previousTaskName || '名称不可用'}→${item.nextTaskName || '名称不可用'}，第${item.reviewRound}轮）`"
              :loading="submittingId === recordKey(item.id)"
              :disabled="submittingId != null && submittingId !== recordKey(item.id)"
              @click="reject(item)"
            >驳回</van-button>
            <van-button
              class="primary-action"
              block
              :aria-label="`通过工序交接（项目 ${item.projectName || '名称不可用'}，${item.previousTaskName || '名称不可用'}→${item.nextTaskName || '名称不可用'}，第${item.reviewRound}轮）`"
              :loading="submittingId === recordKey(item.id)"
              :disabled="submittingId != null && submittingId !== recordKey(item.id)"
              @click="approve(item)"
            >通过</van-button>
          </div>
        </section>

        <section v-else-if="item.rejectReason || item.status === 'rejected'" class="result-note rejected-note">
          <strong>驳回原因</strong>
          <p>{{ item.rejectReason || item.reviewRemark || '未记录' }}</p>
        </section>
        <section v-else-if="item.reviewRemark || item.status === 'approved'" class="result-note">
          <strong>审核意见</strong>
          <p>{{ item.reviewRemark || '未记录' }}</p>
        </section>
      </article>
    </section>
  </main>
</template>

<script setup lang="ts">
import { goBack } from '@/router/goBack'
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showFailToast, showSuccessToast } from 'vant'

import {
  approveProcessHandover,
  getProcessHandoverPage,
  rejectProcessHandover,
  type ProcessHandover
} from '@/api/mobileProcess'
import { normalizeLongId, type LongId } from '@/api/mobileReport'
import { confirmProjectAction } from '@/utils/confirmProjectAction'
import { formatDisplayDateTime } from '@/utils/dateDisplay'

const router = useRouter()
const route = useRoute()
const records = ref<ProcessHandover[]>([])
const loading = ref(false)
const loadError = ref('')
const submittingId = ref<string>()
const rejectReasons = reactive<Record<string, string>>({})

const recordKey = (id: LongId) => normalizeLongId(id) ?? String(id)

const loadRecords = async () => {
  loading.value = true
  loadError.value = ''
  try {
    const page = await getProcessHandoverPage({ pageNo: 1, pageSize: 20,
      status: route.query.status === 'pending' ? 'pending' : undefined })
    records.value = page.list || page.records || []
  } catch (error) {
    loadError.value = error instanceof Error && error.message
      ? error.message
      : '交接审核记录加载失败，请稍后重试'
    showFailToast(loadError.value)
  } finally {
    loading.value = false
  }
}

const approve = async (item: ProcessHandover) => {
  const id = normalizeLongId(item.id)
  if (id === null) {
    showFailToast('交接记录 ID 无效')
    return
  }
  const confirmed = await confirmProjectAction({
    title: '确认通过工序交接',
    message: `项目 ${item.projectName || '名称不可用'} 的工序 ${item.previousTaskName || '名称不可用'} 通过后，下一工序 ${item.nextTaskName || '名称不可用'} 将可以继续处理。`
  })
  if (!confirmed) return
  submittingId.value = id
  try {
    await approveProcessHandover({ id, remark: '' })
    showSuccessToast('上道工序审核通过')
    await loadRecords()
  } finally {
    submittingId.value = undefined
  }
}

const reject = async (item: ProcessHandover) => {
  const id = normalizeLongId(item.id)
  if (id === null) {
    showFailToast('交接记录 ID 无效')
    return
  }
  const reason = rejectReasons[id]?.trim()
  if (!reason) {
    showFailToast('请输入驳回原因')
    return
  }
  const confirmed = await confirmProjectAction({
    title: '确认驳回工序交接',
    message: `项目 ${item.projectName || '名称不可用'} 的工序 ${item.previousTaskName || '名称不可用'} 将退回上道工序修改，本轮交接审核结束。`
  })
  if (!confirmed) return
  submittingId.value = id
  try {
    await rejectProcessHandover({ id, reason })
    showSuccessToast('已驳回上道工序')
    await loadRecords()
  } finally {
    submittingId.value = undefined
  }
}

const statusText = (status: ProcessHandover['status']) => ({
  pending: '待审核',
  approved: '已通过',
  rejected: '已驳回'
}[status] || '未知状态')

const statusTone = (status: ProcessHandover['status']) => ({
  pending: 'warning',
  approved: 'success',
  rejected: 'danger'
}[status] || 'warning')

const formatDateTime = (value: unknown) => formatDisplayDateTime(value, value == null || value === '' ? '未记录' : '日期异常')

onMounted(loadRecords)
</script>

<style scoped>
.handover-page {
  padding: calc(72px + env(safe-area-inset-top)) 12px calc(28px + env(safe-area-inset-bottom));
  background:
    linear-gradient(180deg, rgb(255 255 255 / 92%) 0, rgb(244 247 251 / 98%) 260px),
    var(--ui-canvas);
}

.process-nav {
  padding-top: env(safe-area-inset-top);
  border-bottom: 1px solid var(--ui-border);
  background: rgb(255 255 255 / 97%);
}

.screen-intro,
.review-card,
.state-card {
  border: 1px solid var(--ui-border);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.screen-intro {
  padding: 18px 16px 16px;
  border-radius: var(--ui-radius-lg);
}

.context-label,
.record-label {
  color: var(--ui-gold-700);
  font-size: 12px;
  font-weight: 700;
}

.screen-intro h1 {
  margin: 6px 0 0;
  color: var(--ui-navy-950);
  font-size: 23px;
  line-height: 1.3;
}

.screen-intro p {
  margin: 8px 0 0;
  color: var(--ui-text-secondary);
  font-size: 14px;
  line-height: 1.65;
}

.flow-track {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  margin: 16px 0 0;
  padding: 0;
  list-style: none;
}

.flow-track li {
  position: relative;
  display: grid;
  justify-items: center;
  gap: 7px;
  color: var(--ui-text-secondary);
  font-size: 12px;
  text-align: center;
}

.flow-track li:not(:last-child)::after {
  position: absolute;
  top: 5px;
  left: calc(50% + 8px);
  width: calc(100% - 16px);
  height: 1px;
  background: var(--ui-gold-400);
  content: '';
}

.flow-track li > span {
  z-index: 1;
  width: 11px;
  height: 11px;
  border: 3px solid var(--ui-gold-050);
  border-radius: 50%;
  background: var(--ui-gold-600);
  box-shadow: 0 0 0 1px var(--ui-gold-400);
}

.page-loading {
  margin-top: 56px;
}

.state-card {
  margin-top: 12px;
  padding: 16px;
  border-radius: var(--ui-radius-md);
}

.state-error {
  border-color: rgb(227 73 73 / 30%);
}

.state-card strong {
  color: var(--ui-danger);
  font-size: 15px;
}

.state-card p {
  margin: 6px 0 12px;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.55;
}

.state-card :deep(.van-button) {
  min-height: 44px;
}

.review-list {
  display: grid;
  gap: 12px;
  margin-top: 12px;
}

.review-card {
  overflow: hidden;
  padding: 16px;
  border-radius: var(--ui-radius-lg);
}

.review-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.record-identity {
  min-width: 0;
}

.record-identity h2 {
  margin: 4px 0 0;
  overflow-wrap: anywhere;
  color: var(--ui-navy-950);
  font-size: 18px;
  line-height: 1.35;
}

.record-identity p {
  margin: 5px 0 0;
  color: var(--ui-text-secondary);
  font-family: var(--ui-font-number);
  font-size: 12px;
  line-height: 1.5;
}

.status-pill {
  flex: 0 0 auto;
  min-height: 26px;
  padding: 4px 10px;
  border-radius: 999px;
  color: var(--ui-warning);
  background: rgb(229 150 34 / 12%);
  font-size: 12px;
  font-weight: 700;
}

.status-pill[data-tone='success'] {
  color: var(--ui-success);
  background: rgb(31 157 106 / 11%);
}

.status-pill[data-tone='danger'] {
  color: var(--ui-danger);
  background: rgb(227 73 73 / 10%);
}

.handover-route {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 48px minmax(0, 1fr);
  align-items: center;
  gap: 8px;
  margin-top: 14px;
  padding: 12px;
  border: 1px solid rgb(40 120 232 / 12%);
  border-radius: var(--ui-radius-md);
  background: rgb(247 250 255 / 96%);
}

.handover-route div {
  min-width: 0;
}

.handover-route div:last-child {
  text-align: right;
}

.handover-route div > span {
  display: block;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.handover-route strong {
  display: block;
  margin-top: 4px;
  overflow-wrap: anywhere;
  color: var(--ui-navy-950);
  font-family: var(--ui-font-number);
  font-size: 14px;
}

.route-line {
  position: relative;
  height: 1px;
  background: var(--ui-gold-400);
}

.route-line::after {
  position: absolute;
  top: -4px;
  right: 0;
  width: 8px;
  height: 8px;
  border-top: 1px solid var(--ui-gold-600);
  border-right: 1px solid var(--ui-gold-600);
  content: '';
  transform: rotate(45deg);
}

.review-facts {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
  margin: 14px 0 0;
}

.review-facts div {
  min-width: 0;
  padding: 10px 12px;
  border-left: 3px solid var(--ui-gold-400);
  background: var(--ui-gold-050);
}

.review-facts dt {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.review-facts dd {
  margin: 5px 0 0;
  overflow-wrap: anywhere;
  color: var(--ui-text);
  font-family: var(--ui-font-number);
  font-size: 14px;
  font-weight: 700;
}

.review-remark,
.result-note {
  margin: 12px 0 0;
  color: var(--ui-text-secondary);
  font-size: 14px;
  line-height: 1.6;
}

.review-remark strong {
  display: block;
  margin-bottom: 4px;
  color: var(--ui-text);
  font-size: 13px;
}

.attachment-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
}

.attachment-list a {
  display: inline-flex;
  min-height: 44px;
  align-items: center;
  padding: 8px 12px;
  border: 1px solid rgb(40 120 232 / 25%);
  border-radius: var(--ui-radius-sm);
  color: var(--ui-blue-600);
  background: rgb(247 250 255 / 96%);
  font-size: 13px;
  font-weight: 700;
  text-decoration: none;
}

.review-actions {
  margin-top: 14px;
  padding-top: 14px;
  border-top: 1px solid var(--ui-border);
}

.action-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
}

.action-heading strong {
  color: var(--ui-navy-950);
  font-size: 15px;
}

.action-heading span {
  max-width: 170px;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.45;
  text-align: right;
}

.review-actions :deep(.van-field) {
  min-height: 72px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-sm);
  background: var(--ui-surface);
}

.action-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
  margin-top: 10px;
}

.danger-action,
.rejected-note {
  color: var(--ui-danger);
}

.danger-action {
  border-color: rgb(227 73 73 / 34%);
  background: rgb(255 246 246 / 96%);
}

.result-note {
  padding: 12px;
  border-radius: var(--ui-radius-sm);
  background: rgb(247 250 255 / 96%);
}

.result-note strong,
.result-note p {
  display: block;
  margin: 0;
}

.result-note p {
  margin-top: 4px;
}

.rejected-note {
  background: rgb(255 246 246 / 96%);
}

@media (min-width: 410px) {
  .handover-page {
    padding-right: 16px;
    padding-left: 16px;
  }
}

@media (max-width: 374px) {
  .review-facts,
  .action-grid {
    grid-template-columns: 1fr;
  }

  .action-heading {
    display: block;
  }

  .action-heading span {
    display: block;
    max-width: none;
    margin-top: 4px;
    text-align: left;
  }
}
</style>
