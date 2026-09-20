import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { dirname, resolve } from 'node:path'
import test from 'node:test'
import { fileURLToPath } from 'node:url'

const pcRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../..')
const readPcFile = (relativePath) => readFile(resolve(pcRoot, relativePath), 'utf8')

test('PC signoff form leaves omitted warranty dates for the backend outbound-date default', async () => {
  const source = await readPcFile('src/views/project/deliverySignoff/DeliverySignoffForm.vue')

  assert.match(source, /warrantyStartDate: formData\.warrantyStartDate \|\| undefined/)
  assert.match(source, /warrantyEndDate: formData\.warrantyEndDate \|\| undefined/)
})

test('outbound and signoff details expose project-scoped operation-log evidence', async () => {
  const api = await readPcFile('src/api/project/operationLog/index.ts')
  const panel = await readPcFile('src/views/project/shared/ProjectOperationLogPanel.vue')
  const outbound = await readPcFile('src/views/project/productOutbound/index.vue')
  const signoff = await readPcFile('src/views/project/deliverySignoff/index.vue')

  assert.match(api, /url: '\/project\/operation-log\/page'/)
  assert.match(panel, /v-model:limit="pageSize"/)
  assert.match(panel, /reactive\(createOperationLogPanelState\(\)\)/)
  assert.match(panel, /createOperationLogPanelController\(\{/)
  assert.match(panel, /getPage: ProjectOperationLogApi\.getPage/)
  assert.match(panel, /await controller\.load\(\{/)
  assert.doesNotMatch(panel, /beforeSnapshot|afterSnapshot/)
  assert.match(panel, /projectId/)
  assert.match(outbound, /<ProjectOperationLogPanel/)
  assert.match(outbound, /DOCUMENT_OBJECT_CODE/)
  assert.match(signoff, /<ProjectOperationLogPanel/)
  assert.match(signoff, /project_delivery_signoff/)
})
