<template>
  <section class="operation-log-panel" aria-label="操作日志">
    <header class="operation-log-panel__header">
      <div class="operation-log-panel__title">
        <span class="operation-log-panel__title-icon" aria-hidden="true">
          <Icon icon="ep:clock" />
        </span>
        <div>
          <p class="operation-log-panel__eyebrow">AUDIT TRAIL</p>
          <h3>操作日志</h3>
          <p class="operation-log-panel__description">按操作时间倒序保留业务动作与追溯信息</p>
        </div>
      </div>
      <div class="operation-log-panel__header-actions">
        <div class="operation-log-panel__count" role="status" aria-live="polite">
          <strong>{{ total }}</strong>
          <span>条记录</span>
        </div>
        <el-button
          :aria-label="loading ? '正在刷新操作日志' : '刷新操作日志'"
          :disabled="loading || !currentScope"
          link
          type="primary"
          @click="loadLogs"
        >
          <Icon class="mr-5px" icon="ep:refresh" />刷新
        </el-button>
      </div>
    </header>

    <div v-if="!currentScope" class="operation-log-panel__state" role="status">
      <span class="operation-log-panel__state-icon" aria-hidden="true"><Icon icon="ep:document" /></span>
      <div>
        <strong>等待业务对象</strong>
        <p>打开一条业务记录后，这里会显示对应的操作轨迹。</p>
      </div>
    </div>

    <div v-if="currentScope && errorMessage" class="operation-log-panel__error" role="alert">
      <span class="operation-log-panel__state-icon" aria-hidden="true"><Icon icon="ep:warning" /></span>
      <div>
        <strong>操作日志加载失败</strong>
        <p>{{ errorMessage }}，原有记录仍然保留。</p>
      </div>
      <el-button plain type="primary" @click="loadLogs">重新加载</el-button>
    </div>

    <div v-if="currentScope" v-loading="loading" class="operation-log-panel__body">
      <ol v-if="logs.length" class="operation-log-panel__timeline">
        <li v-for="log in logs" :key="formatIdentifier(log.id)" class="operation-log-panel__entry">
          <span class="operation-log-panel__node" aria-hidden="true"></span>
          <article class="operation-log-panel__record">
            <header class="operation-log-panel__record-header">
              <div class="operation-log-panel__record-heading">
                <strong>{{ log.actionName || '业务操作' }}</strong>
              </div>
              <time>{{ formatDisplayDateTime(log.operateTime, log.operateTime == null || log.operateTime === '' ? '—' : '日期异常') }}</time>
            </header>

            <dl class="operation-log-panel__meta">
              <div>
                <dt>操作人</dt>
                <dd>{{ formatBusinessName(log.operatorUserName, log.operatorUserId) }}</dd>
              </div>
              <div>
                <dt>操作部门</dt>
                <dd>{{ formatBusinessName(log.operatorDeptName, log.operatorDeptId) }}</dd>
              </div>
              <div>
                <dt>项目名称</dt>
                <dd>{{ formatBusinessName(log.projectName, log.projectId) }}</dd>
              </div>
              <div v-if="getBusinessDocumentName(log)">
                <dt>业务单据</dt>
                <dd>{{ getBusinessDocumentName(log) }}</dd>
              </div>
            </dl>

            <div class="operation-log-panel__copy">
              <div>
                <span>操作原因</span>
                <p>{{ log.reason || '-' }}</p>
              </div>
              <div>
                <span>操作备注</span>
                <p>{{ log.remark || '-' }}</p>
              </div>
            </div>
          </article>
        </li>
      </ol>
      <el-skeleton v-else-if="loading" :rows="4" animated />
      <el-empty v-else description="暂无操作日志" :image-size="72" />
    </div>

    <Pagination
      v-if="currentScope && total > pageSize"
      v-model:page="pageNo"
      v-model:limit="pageSize"
      :total="total"
      @pagination="loadLogs"
    />
  </section>
</template>

<script lang="ts" setup>
import {
  ProjectOperationLogApi,
  type ProjectOperationLogObjectCode,
  type ProjectOperationLogPageResult,
  type ProjectOperationLogVO
} from '@/api/project/operationLog'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatBusinessName } from './businessDisplay'
import {
  createOperationLogPanelController,
  createOperationLogPanelState
} from './operationLogPanel.mjs'

type OperationLogScope =
  | { type: 'object'; projectId?: string | number; objectCode: ProjectOperationLogObjectCode; bizId: string | number }
  | { type: 'project'; projectId: string | number }
  | { type: 'contract'; contractId: string | number }

const props = defineProps<{
  scope?: OperationLogScope
  projectId?: string | number
  objectCode?: ProjectOperationLogObjectCode
  bizId?: string | number
}>()

const state = reactive<
  Omit<ReturnType<typeof createOperationLogPanelState>, 'logs'> & { logs: ProjectOperationLogVO[] }
>(createOperationLogPanelState())
const { pageNo, pageSize, total, logs, loading, errorMessage } = toRefs(state)

const currentScope = computed<OperationLogScope | null>(() => {
  if (props.scope) return props.scope
  if (props.projectId == null || props.objectCode == null || props.bizId == null) return null
  return { type: 'object', projectId: props.projectId, objectCode: props.objectCode, bizId: props.bizId }
})

const currentScopeKey = computed<string | null>(() => {
  const scope = currentScope.value
  if (!scope) return null
  if (scope.type === 'object') return [scope.type, scope.projectId, scope.objectCode, scope.bizId].map(String).join('|')
  if (scope.type === 'project') return [scope.type, scope.projectId].map(String).join('|')
  return [scope.type, scope.contractId].map(String).join('|')
})

const guardScopeResult = async <T extends () => Promise<ProjectOperationLogPageResult>>(
  request: T
): Promise<ProjectOperationLogPageResult> => {
  const requestScopeKey = currentScopeKey.value
  const result = await request()
  if (requestScopeKey === currentScopeKey.value) return result
  return { list: state.logs, total: state.total }
}

const controller = createOperationLogPanelController({
  state,
  getPage: (params: Parameters<typeof ProjectOperationLogApi.getPage>[0]) =>
    guardScopeResult(() => ProjectOperationLogApi.getPage(params)),
  getProjectPage: (params: Parameters<typeof ProjectOperationLogApi.getProjectPage>[0]) =>
    guardScopeResult(() => ProjectOperationLogApi.getProjectPage(params)),
  getContractPage: (params: Parameters<typeof ProjectOperationLogApi.getContractPage>[0]) =>
    guardScopeResult(() => ProjectOperationLogApi.getContractPage(params))
})

const formatIdentifier = (value: string | number | null | undefined) => value == null ? '-' : String(value)
const getBusinessDocumentName = (log: ProjectOperationLogVO) =>
  String(log.bizNo ?? '').trim() || String(log.bizDescription ?? '').trim()

const loadLogs = async () => {
  const scope = currentScope.value
  if (!scope) return
  await controller.load({ ...scope })
}

watch(currentScopeKey, (nextScopeKey, previousScopeKey) => {
  pageNo.value = 1
  if (!nextScopeKey) {
    logs.value = []
    total.value = 0
    errorMessage.value = ''
    loading.value = false
    return
  }
  if (previousScopeKey && previousScopeKey !== nextScopeKey) {
    logs.value = []
    total.value = 0
  }
  void loadLogs()
}, { immediate: true })
</script>

<style scoped>
.operation-log-panel {
  color: var(--ui-text);
}

.operation-log-panel__header,
.operation-log-panel__title,
.operation-log-panel__header-actions,
.operation-log-panel__record-header,
.operation-log-panel__record-heading,
.operation-log-panel__error,
.operation-log-panel__state {
  display: flex;
  align-items: center;
}

.operation-log-panel__header {
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 16px;
  padding: 2px 0 14px;
  border-bottom: 1px solid var(--ui-border);
}

.operation-log-panel__title {
  min-width: 0;
  gap: 12px;
}

.operation-log-panel__title-icon {
  display: grid;
  width: 42px;
  height: 42px;
  flex: 0 0 42px;
  place-items: center;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-gold-050);
  color: var(--ui-gold-700);
  font-size: 19px;
}

.operation-log-panel__eyebrow {
  margin: 0 0 2px;
  color: var(--ui-gold-700);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: .14em;
}

.operation-log-panel__title h3 {
  margin: 0;
  color: var(--ui-navy-950);
  font-size: 17px;
  line-height: 1.35;
}

.operation-log-panel__description {
  margin: 3px 0 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.5;
}

.operation-log-panel__header-actions {
  flex: 0 0 auto;
  gap: 16px;
}

.operation-log-panel__count {
  display: flex;
  align-items: baseline;
  gap: 5px;
  padding-left: 16px;
  border-left: 1px solid var(--ui-border);
  white-space: nowrap;
}

.operation-log-panel__count strong {
  color: var(--ui-navy-900);
  font: 700 24px/1 'DIN Alternate', 'Microsoft YaHei', sans-serif;
  font-variant-numeric: tabular-nums;
}

.operation-log-panel__count span {
  color: var(--ui-text-secondary);
  font-size: 11px;
}

.operation-log-panel__body {
  min-height: 96px;
}

.operation-log-panel__timeline {
  display: grid;
  gap: 0;
  margin: 0;
  padding: 0;
  list-style: none;
}

.operation-log-panel__entry {
  position: relative;
  display: grid;
  grid-template-columns: 18px minmax(0, 1fr);
  gap: 12px;
  padding-bottom: 14px;
}

.operation-log-panel__entry:not(:last-child)::before {
  position: absolute;
  top: 15px;
  bottom: -2px;
  left: 6px;
  width: 1px;
  background: var(--ui-border);
  content: '';
}

.operation-log-panel__node {
  z-index: 1;
  width: 10px;
  height: 10px;
  margin-top: 14px;
  border: 3px solid var(--ui-gold-050);
  border-radius: 50%;
  background: var(--ui-blue-600);
  box-shadow: 0 0 0 1px var(--ui-blue-600);
  box-sizing: content-box;
}

.operation-log-panel__record {
  min-width: 0;
  overflow: hidden;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
  transition: border-color var(--ui-motion-fast) var(--ui-ease-out),
    box-shadow var(--ui-motion-fast) var(--ui-ease-out);
}

.operation-log-panel__record:hover {
  border-color: rgb(40 120 232 / 32%);
  box-shadow: var(--ui-shadow-float);
}

.operation-log-panel__record-header {
  justify-content: space-between;
  gap: 16px;
  padding: 13px 15px;
  border-bottom: 1px solid var(--ui-border);
  background: var(--ui-canvas);
}

.operation-log-panel__record-heading {
  min-width: 0;
  flex-wrap: wrap;
  gap: 8px;
}

.operation-log-panel__record-heading strong {
  overflow-wrap: anywhere;
  color: var(--ui-navy-800);
  font-size: 14px;
}

.operation-log-panel__record-header time {
  flex: 0 0 auto;
  color: var(--ui-text-secondary);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.operation-log-panel__meta {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  margin: 0;
  border-bottom: 1px solid var(--ui-border);
}

.operation-log-panel__meta > div {
  min-width: 0;
  padding: 10px 15px;
  border-right: 1px solid var(--ui-border);
  border-bottom: 1px solid var(--ui-border);
}

.operation-log-panel__meta > div:nth-child(3n) {
  border-right: 0;
}

.operation-log-panel__meta dt,
.operation-log-panel__copy span {
  color: var(--ui-text-secondary);
  font-size: 11px;
}

.operation-log-panel__meta dd {
  margin: 4px 0 0;
  overflow-wrap: anywhere;
  color: var(--ui-text);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

.operation-log-panel__copy {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 18px;
  padding: 13px 15px 15px;
}

.operation-log-panel__copy p {
  margin: 4px 0 0;
  color: var(--ui-text);
  font-size: 12px;
  line-height: 1.65;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.operation-log-panel__error,
.operation-log-panel__state {
  align-items: flex-start;
  gap: 13px;
  min-height: 72px;
  padding: 16px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-canvas);
}

.operation-log-panel__error {
  border-left: 4px solid var(--ui-danger);
}

.operation-log-panel__state {
  border-left: 4px solid var(--ui-blue-600);
}

.operation-log-panel__state--permission {
  border-left-color: var(--ui-text-secondary);
}

.operation-log-panel__state-icon {
  display: inline-flex;
  width: 38px;
  height: 38px;
  flex: 0 0 38px;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: var(--ui-surface);
  color: var(--ui-danger);
  font-size: 18px;
}

.operation-log-panel__state--permission .operation-log-panel__state-icon,
.operation-log-panel__state:not(.operation-log-panel__state--permission) .operation-log-panel__state-icon {
  color: var(--ui-blue-600);
}

.operation-log-panel__error > div,
.operation-log-panel__state > div {
  min-width: 0;
  flex: 1;
}

.operation-log-panel__error strong,
.operation-log-panel__state strong {
  color: var(--ui-navy-900);
  font-size: 14px;
}

.operation-log-panel__error p,
.operation-log-panel__state p {
  margin: 4px 0 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.55;
}

.operation-log-panel :deep(.pagination-container) {
  margin: 4px 0 0;
}

.operation-log-panel :deep(.el-button:focus-visible) {
  outline: 3px solid rgb(40 120 232 / 22%);
  outline-offset: 2px;
}

@media (max-width: 760px) {
  .operation-log-panel__header,
  .operation-log-panel__record-header,
  .operation-log-panel__error,
  .operation-log-panel__state {
    align-items: flex-start;
  }

  .operation-log-panel__header,
  .operation-log-panel__record-header {
    flex-direction: column;
  }

  .operation-log-panel__header-actions {
    width: 100%;
    justify-content: space-between;
  }

  .operation-log-panel__count {
    padding-left: 0;
    border-left: 0;
  }

  .operation-log-panel__meta {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .operation-log-panel__meta > div:nth-child(3n) {
    border-right: 1px solid var(--ui-border);
  }

  .operation-log-panel__meta > div:nth-child(2n) {
    border-right: 0;
  }

  .operation-log-panel__copy {
    grid-template-columns: minmax(0, 1fr);
    gap: 12px;
  }

  .operation-log-panel__error {
    flex-wrap: wrap;
  }

  .operation-log-panel__error .el-button {
    margin-left: 51px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .operation-log-panel,
  .operation-log-panel :deep(*) {
    animation-duration: 0.01ms !important;
    animation-iteration-count: 1 !important;
    scroll-behavior: auto !important;
    transition-duration: 0.01ms !important;
  }
}
</style>
