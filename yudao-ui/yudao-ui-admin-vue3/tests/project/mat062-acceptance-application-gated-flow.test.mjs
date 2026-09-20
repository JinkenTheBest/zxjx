import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import path from 'node:path'
import { test } from 'node:test'
import { fileURLToPath } from 'node:url'

const pcRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const repoRoot = path.resolve(pcRoot, '../..')

const read = (relativePath) => readFile(path.join(repoRoot, relativePath), 'utf8')

test('验收申请按项目发起且不再绑定工序任务', async () => {
  const source = await read(
    'yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue'
  )

  assert.match(source, /data-field="form-projectId"/)
  assert.doesNotMatch(source, /ProjectProcessTaskApi/)
  assert.doesNotMatch(source, /data-field="form-processTaskId"/)
  assert.doesNotMatch(source, /getProcessTaskPage\(/)
  assert.match(source, /const data:[\s\S]*projectId:\s*formData\.projectId/)
  assert.doesNotMatch(source, /v-hasPermi="\['project:acceptance-application:update'\]"/)
  assert.match(source, /v-hasPermi="\['project:acceptance-record:create'\]"/)
})

test('PC质量验收仅展示历史记录，不提供直接新增入口', async () => {
  const source = await read(
    'yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue'
  )

  assert.doesNotMatch(source, /data-test="quality-acceptance-create"/)
  assert.doesNotMatch(source, /ProjectAcceptanceApi\.createAcceptance/)
  assert.match(source, /验收申请/)
})

test('H5旧批次入口转到验收申请且客户端不再暴露直接创建接口', async () => {
  const [router, api] = await Promise.all([
    read('mobile-h5/src/router/index.ts'),
    read('mobile-h5/src/api/mobileAcceptance.ts')
  ])

  assert.doesNotMatch(router, /import BatchAcceptancePage/)
  assert.match(router, /path:\s*'\/acceptance\/batch'[\s\S]*redirect:\s*'\/acceptance\/application\/create'/)
  assert.doesNotMatch(api, /createAcceptanceBatch/)
  assert.doesNotMatch(api, /\/project\/mobile\/acceptance-record\/create/)
})

test('PC和H5后端不再提供直接创建验收记录的Controller入口', async () => {
  const [pcController, mobileController] = await Promise.all([
    read(
      'yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/quality/ProjectAcceptanceController.java'
    ),
    read(
      'yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/mobile/ProjectMobileAcceptanceController.java'
    )
  ])

  assert.doesNotMatch(pcController, /@PostMapping\("\/create"\)/)
  assert.doesNotMatch(mobileController, /@PostMapping\("\/acceptance-record\/create"\)/)
})
