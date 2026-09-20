import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { dirname, resolve } from 'node:path'
import test from 'node:test'
import { fileURLToPath } from 'node:url'

const repositoryRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../../../..')
const pcRoot = resolve(repositoryRoot, 'yudao-ui/yudao-ui-admin-vue3')

const readPcFile = (relativePath) => readFile(resolve(pcRoot, relativePath), 'utf8')

test('seed rework component has its canonical PC page', async () => {
  const seed = await readFile(resolve(repositoryRoot, 'db/seed.sql'), 'utf8')
  const component = 'project/reworkRecord/index'

  assert.ok(seed.includes(`'${component}'`))
  const page = await readPcFile(`src/views/${component}.vue`)
  assert.match(page, /ProjectReworkRecord/)
  assert.match(page, /ProjectReworkRecordApi\.getReworkPage/)
  assert.match(page, /ProjectReworkRecordApi\.finishRework/)
  assert.match(page, /pending_rectification/)
  assert.match(page, /rectifying/)
  assert.match(page, /pending_recheck/)
})

test('PC rework API matches the existing backend contract', async () => {
  const source = await readPcFile('src/api/project/quality/reworkRecord.ts')

  assert.match(source, /request\.get\(\{\s*url:\s*['"]\/project\/rework-record\/page['"]/)
  assert.match(source, /request\.get\(\{\s*url:\s*['"]\/project\/rework-record\/get['"]/)
  assert.match(source, /request\.post\(\{\s*url:\s*['"]\/project\/rework-record\/finish['"]/)
  for (const field of ['acceptanceId', 'roundNo', 'reason', 'requirement', 'status']) {
    assert.match(source, new RegExp(`${field}\\??:`), `missing ${field}`)
  }
})

test('PC rework page only finishes active rectification statuses', async () => {
  const source = await readPcFile('src/views/project/reworkRecord/index.vue')

  assert.match(
    source,
    /\['pending_rectification',\s*'rectifying'\]\.includes\(row\.status\)/
  )
  assert.match(source, /v-hasPermi="\['project:rework-record:update'\]"/)
  assert.match(source, /costAmount/)
  assert.match(source, /attachmentUrls/)
  assert.match(source, /remark/)
  assert.match(source, /message\.confirm/)
})
