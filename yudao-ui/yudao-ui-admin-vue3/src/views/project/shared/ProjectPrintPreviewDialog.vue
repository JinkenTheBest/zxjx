<template>
  <Dialog v-model="visible" title="打印预览" width="min(900px, calc(100vw - 32px))">
    <div v-loading="loading" class="print-preview">
      <div v-if="errorMessage" class="print-preview__error" role="alert">
        <el-alert :closable="false" :title="errorMessage" show-icon type="error" />
        <el-button plain type="primary" @click="loadPreview">重新加载</el-button>
      </div>

      <article v-if="preview" class="print-preview__sheet" aria-label="业务单据打印内容">
        <header class="print-preview__header">
          <div>
            <span class="print-preview__eyebrow">PROJECT DOCUMENT</span>
            <h2>业务单据</h2>
            <p>业务单据打印预览</p>
          </div>
        </header>

        <section class="print-preview__content" aria-labelledby="print-preview-fields-title">
          <div class="print-preview__section-heading">
            <h3 id="print-preview-fields-title">单据内容</h3>
            <span>{{ previewRows.length }} 个字段</span>
          </div>
          <dl v-if="previewRows.length" class="print-preview__fields">
            <div v-for="row in previewRows" :key="row.key" class="print-preview__field">
              <dt>{{ row.label }}</dt>
              <dd v-if="row.items" class="print-preview__structured">
                <div v-for="(item, index) in row.items" :key="`${row.key}-${item.path}-${index}`">
                  <span v-if="item.path">{{ item.path }}</span>
                  <strong>{{ item.value }}</strong>
                </div>
              </dd>
              <dd v-else>{{ row.value }}</dd>
            </div>
          </dl>
          <el-empty v-else description="暂无可预览字段" :image-size="72" />
        </section>

        <footer class="print-preview__document-footer">
          <span>系统生成</span>
          <span>内容以当前业务数据为准</span>
        </footer>
      </article>
    </div>
    <template #footer>
      <div class="print-preview__dialog-footer">
        <span>预览样式不会改变单据字段或打印数据。</span>
        <el-button @click="visible = false">关闭</el-button>
      </div>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
import { ProjectPrintApi, type ProjectPrintPreviewVO } from '@/api/project/printTemplate'
import { createPrintPreviewRows } from './projectPrintDisplay'

defineOptions({ name: 'ProjectPrintPreviewDialog' })

const props = defineProps<{
  objectCode: string
  bizId: string | number
}>()

const visible = ref(false)
const loading = ref(false)
const errorMessage = ref('')
const preview = ref<ProjectPrintPreviewVO>()
let latestRequestId = 0

const previewRows = computed(() => preview.value ? createPrintPreviewRows(preview.value) : [])

const loadPreview = async () => {
  const requestId = ++latestRequestId
  loading.value = true
  errorMessage.value = ''
  try {
    const data = await ProjectPrintApi.preview(props.objectCode, props.bizId)
    if (requestId !== latestRequestId) return
    preview.value = data
  } catch {
    if (requestId !== latestRequestId) return
    errorMessage.value = '打印预览加载失败，请重试'
  } finally {
    if (requestId === latestRequestId) loading.value = false
  }
}

const open = () => {
  visible.value = true
  void loadPreview()
}

watch(
  () => [props.objectCode, props.bizId],
  () => {
    latestRequestId += 1
    loading.value = false
    errorMessage.value = ''
    preview.value = undefined
    if (visible.value) void loadPreview()
  }
)

defineExpose({ open })
</script>

<style scoped>
.print-preview {
  min-height: 220px;
  color: var(--ui-text);
}

.print-preview__error {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 18px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-surface);
}

.print-preview__error :deep(.el-alert) {
  flex: 1;
}

.print-preview__sheet {
  overflow: hidden;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.print-preview__header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 24px;
  padding: 24px 28px 20px;
  border-bottom: 2px solid var(--ui-navy-900);
  background: linear-gradient(135deg, var(--ui-gold-050), var(--ui-surface) 60%);
}

.print-preview__eyebrow {
  color: var(--ui-gold-700);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.14em;
}

.print-preview__header h2 {
  margin: 5px 0 3px;
  color: var(--ui-navy-950);
  font-size: 24px;
}

.print-preview__header p {
  margin: 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.print-preview__section-heading span,
.print-preview__document-footer,
.print-preview__dialog-footer > span {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.print-preview__content {
  padding: 22px 28px;
}

.print-preview__section-heading {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 14px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--ui-border);
}

.print-preview__section-heading h3 {
  margin: 0;
  color: var(--ui-navy-950);
  font-size: 16px;
}

.print-preview__fields {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  margin: 0;
  border-top: 1px solid var(--ui-border);
  border-left: 1px solid var(--ui-border);
}

.print-preview__field {
  display: grid;
  grid-template-columns: minmax(110px, 34%) minmax(0, 1fr);
  min-height: 46px;
  border-right: 1px solid var(--ui-border);
  border-bottom: 1px solid var(--ui-border);
}

.print-preview__field dt,
.print-preview__field dd {
  margin: 0;
  padding: 11px 12px;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.print-preview__field dt {
  background: #f8fafc;
  color: var(--ui-text-secondary);
  font-size: 12px;
  font-weight: 600;
}

.print-preview__field dd {
  color: var(--ui-text);
  font-size: 13px;
}

.print-preview__structured {
  display: grid;
  gap: 8px;
}

.print-preview__structured > div {
  display: grid;
  grid-template-columns: minmax(80px, 0.8fr) minmax(0, 1.2fr);
  gap: 10px;
}

.print-preview__structured span {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.print-preview__structured strong {
  font-weight: 500;
}

.print-preview__document-footer,
.print-preview__dialog-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.print-preview__document-footer {
  padding: 14px 28px;
  border-top: 1px solid var(--ui-border);
}

.print-preview__dialog-footer {
  width: 100%;
}

@media (max-width: 700px) {
  .print-preview__header,
  .print-preview__dialog-footer {
    align-items: flex-start;
    flex-direction: column;
  }

  .print-preview__fields {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media print {
  .print-preview__sheet {
    border: 0;
    border-radius: 0;
    box-shadow: none;
  }
}

@media (prefers-reduced-motion: reduce) {
  .print-preview,
  .print-preview :deep(*) {
    animation-duration: 0.01ms !important;
    animation-iteration-count: 1 !important;
    transition-duration: 0.01ms !important;
  }
}
</style>
