import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import path from 'node:path'
import test from 'node:test'
import { fileURLToPath } from 'node:url'

const pcRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')

test('outbound detail rows use the shared searchable material selector', async () => {
  const source = await readFile(
    path.join(pcRoot, 'src/views/project/productOutbound/ProductOutboundForm.vue'),
    'utf8'
  )
  assert.match(source, /<MaterialSelect\s+v-model="row\.materialId"/)
  assert.match(source, /label="物料 \*"/)
  assert.match(source, /message: '请选择物料'/)
  assert.doesNotMatch(source, /label="物料 ID \*"/)
  assert.doesNotMatch(source, /placeholder="物料 ID"/)
})
