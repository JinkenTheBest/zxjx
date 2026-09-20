import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { dirname, resolve } from 'node:path'
import test from 'node:test'
import { fileURLToPath } from 'node:url'

const pcRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../..')
const repoRoot = resolve(pcRoot, '../..')

const readPcFile = (relativePath) => readFile(resolve(pcRoot, relativePath), 'utf8')
const readRepoFile = (relativePath) => readFile(resolve(repoRoot, relativePath), 'utf8')

const assertTokens = (source, tokens) => {
  for (const token of tokens) {
    assert.ok(source.includes(token), `missing token: ${token}`)
  }
}

test('outbound detail embeds print preview and attachments for the visible business object', async () => {
  const source = await readPcFile('src/views/project/productOutbound/index.vue')

  assertTokens(source, [
    "import ProjectAttachmentPanel from '@/views/project/shared/ProjectAttachmentPanel.vue'",
    "import ProjectPrintPreviewDialog from '@/views/project/shared/ProjectPrintPreviewDialog.vue'",
    "const DOCUMENT_OBJECT_CODE = 'project_product_outbound'",
    '@click="openPrintPreview"',
    '<ProjectAttachmentPanel',
    ':object-code="DOCUMENT_OBJECT_CODE"',
    ':biz-id="detail.id"',
    '<ProjectPrintPreviewDialog',
    'ref="printPreviewRef"',
    'printPreviewRef.value.open()',
    "throw new Error('打印预览组件未就绪')"
  ])
  assert.doesNotMatch(source, /project:(?:attachment|print-template):query/)

  const detailStart = source.indexOf('<template v-else-if="detail">')
  const attachmentStart = source.indexOf('<ProjectAttachmentPanel')
  const printStart = source.indexOf('<ProjectPrintPreviewDialog')
  assert.ok(detailStart >= 0, 'outbound detail must keep a success-only content branch')
  assert.ok(attachmentStart > detailStart, 'attachments must mount only after detail data is available')
  assert.ok(printStart > detailStart, 'print preview must bind to an already loaded business record')
})

test('outbound is a backend-supported object for both attachment and print adapters', async () => {
  const attachmentAdapter = await readRepoFile(
    'yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/attachment/adapter/ProjectAttachmentProductOutboundAdapter.java'
  )
  const printAdapter = await readRepoFile(
    'yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/print/adapter/ProjectPrintOutboundAdapter.java'
  )

  for (const adapter of [attachmentAdapter, printAdapter]) {
    assert.match(adapter, /OBJECT_CODE\s*=\s*"project_product_outbound"/)
  }
})
