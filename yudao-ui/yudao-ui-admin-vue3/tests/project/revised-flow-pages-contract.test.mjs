import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { dirname, resolve } from 'node:path'
import test from 'node:test'
import { fileURLToPath, pathToFileURL } from 'node:url'

const projectRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../../../..')
const pcRoot = resolve(projectRoot, 'yudao-ui/yudao-ui-admin-vue3')

const readProjectFile = (relativePath) => readFile(resolve(projectRoot, relativePath), 'utf8')
const readPcFile = (relativePath) => readFile(resolve(pcRoot, relativePath), 'utf8')

const assertTokens = (source, tokens) => {
  for (const token of tokens) {
    assert.ok(source.includes(token), `missing token: ${token}`)
  }
}

const readBlock = (source, startToken, endToken) => {
  const start = source.indexOf(startToken)
  assert.notEqual(start, -1, `missing block start: ${startToken}`)
  const end = source.indexOf(endToken, start)
  assert.notEqual(end, -1, `missing block end: ${endToken}`)
  return source.slice(start, end)
}

test('seed menu components point only at the bounded revised-flow page paths', async () => {
  const seed = await readProjectFile('db/seed.sql')
  const migration = await readProjectFile('db/project_revised_flow_migration_20260713.sql')

  for (const component of [
    'project/process/handover/index',
    'project/quality/acceptance/index',
    'project/material/inbound/index',
    'project/contract/index'
  ]) {
    assert.ok(seed.includes(`'${component}'`), `missing menu component ${component}`)
  }
  assert.doesNotMatch(seed, /project\/(processHandover|acceptanceRecord|productInbound)\/index/)
  for (const component of [
    'project/process/handover/index',
    'project/quality/acceptance/index',
    'project/material/inbound/index'
  ]) {
    assert.ok(migration.includes(`'${component}'`), `migration does not upgrade ${component}`)
  }

  const dataProcedure = migration.indexOf('CREATE PROCEDURE `project_revised_flow_data_20260713`')
  const closeInboundCursor = migration.indexOf('CLOSE inbound_cursor', dataProcedure)
  const menuUpdate = migration.indexOf('UPDATE `system_menu`', dataProcedure)
  const finalCommit = migration.indexOf('COMMIT', menuUpdate)
  assert.ok(
    dataProcedure >= 0 &&
      closeInboundCursor > dataProcedure &&
      menuUpdate > closeInboundCursor &&
      finalCommit > menuUpdate,
    'migration must activate revised PC routes only after data allocation succeeds'
  )
  assert.equal(
    migration.slice(0, dataProcedure).includes('UPDATE `system_menu`'),
    false,
    'schema phase must not activate revised PC routes'
  )
})

test('handover page loads pending/history data and guards approve or reasoned reject', async () => {
  const source = await readPcFile('src/views/project/process/handover/index.vue')

  assertTokens(source, [
    'ProjectProcessHandoverApi.getHandoverPage',
    'ProjectProcessHandoverApi.approveHandover',
    'ProjectProcessHandoverApi.rejectHandover',
    "row.status === 'pending'",
    'rejectReason.value.trim()',
    '驳回原因不能为空',
    'message.confirm',
    '同一上序完工提交只产生一条待审记录；驳回整改后重新提交会进入新的审核轮次。',
    'v-hasPermi="[\'project:process-handover:update\']"'
  ])
  assert.doesNotMatch(source, /每道工序只产生一次交接审核/)
})

test('acceptance page is read-only and directs users to the acceptance application flow', async () => {
  const source = await readPcFile('src/views/project/quality/acceptance/index.vue')

  assertTokens(source, [
    'ProjectAcceptanceApi.getAcceptancePage',
    '验收记录由已提交的验收申请处理后生成',
    '本页只展示验收结果；请先在“验收申请”创建并提交申请',
    "mixed: { label: '部分合格'",
    "mixed: '部分合格'",
    'ProjectAcceptanceApi.getAcceptance'
  ])
  assert.doesNotMatch(source, /ProjectAcceptanceApi\.createAcceptance/)
  assert.doesNotMatch(source, />\s*新增分批验收\s*</)
})

test('quantity helpers compare DECIMAL(18,4) values without IEEE-754 equality errors', async () => {
  const moduleUrl = pathToFileURL(resolve(pcRoot, 'src/views/project/shared/quantity.mjs')).href
  const { quantitiesEqual, quantityExceeds, sumScaledQuantities, toScaledQuantity } = await import(
    moduleUrl
  )

  assert.equal(toScaledQuantity(0.1 + 0.2), 3000n)
  assert.equal(quantitiesEqual(0.3, 0.1 + 0.2), true)
  assert.equal(quantityExceeds(1.0001, 1), true)
  assert.equal(sumScaledQuantities([0.1, 0.2, 0.0001]), 3001n)
})

test('dangerous-action confirmation treats only dialog cancellation as a no-op', async () => {
  const moduleUrl = pathToFileURL(
    resolve(pcRoot, 'src/views/project/shared/confirmProjectAction.mjs')
  ).href
  const { confirmProjectAction } = await import(moduleUrl)

  assert.equal(await confirmProjectAction(async () => undefined, 'confirm'), true)
  assert.equal(await confirmProjectAction(async () => Promise.reject('cancel'), 'confirm'), false)
  assert.equal(await confirmProjectAction(async () => Promise.reject('close'), 'confirm'), false)

  const apiError = new Error('confirmation service unavailable')
  await assert.rejects(
    () => confirmProjectAction(async () => Promise.reject(apiError), 'confirm'),
    apiError
  )
})

test('inbound page carries multiple acceptance-source items and confirms only within capacity', async () => {
  const source = await readPcFile('src/views/project/material/inbound/index.vue')

  assertTokens(source, [
    'ProjectProductInboundApi.getInboundPage',
    'ProjectAcceptanceApi.getInboundCapacity',
    'ProjectProductInboundApi.createInbound',
    'ProjectProductInboundApi.confirmInbound',
    'acceptanceRecordId',
    'formData.items',
    'addInboundItem',
    'removeInboundItem',
    'validateInboundItems',
    'requestedByAcceptanceId',
    'sumScaledQuantities',
    'quantityExceeds',
    'items: formData.items.map',
    'checkPermi([CREATE_INBOUND_PERMISSION]) && checkPermi([CONFIRM_INBOUND_PERMISSION])',
    "dayjs().format('YYYY-MM-DD')",
    ':precision="4"',
    '确认入库后将增加库存'
  ])
  assert.match(
    source,
    /const formData = reactive<InboundFormData>\(\{[\s\S]*?\n\s*projectId: undefined,/,
    'inbound form must not coerce an unselected project to ID 1'
  )
  assert.doesNotMatch(source, /projectId:\s*queryParams\.projectId\s*\?\?\s*0/)
  assert.match(
    source,
    /const createInboundItem = \(\): InboundItemFormData => \(\{[\s\S]*?materialId: undefined,/,
    'an empty material must remain undefined instead of being coerced to ID 1'
  )
  assert.doesNotMatch(source, /materialId:\s*0/)
  assert.doesNotMatch(source, /new Date\(\)\.toISOString\(\)/)
})

test('inbound confirmation propagates refresh failure without reporting confirmation failure', async () => {
  const { confirmInboundThenRefresh } = await import(
    '../../src/views/project/material/inbound/confirmInboundThenRefresh.mjs'
  )
  const refreshError = new Error('inbound list refresh failed')
  const calls = []

  await assert.rejects(
    () =>
      confirmInboundThenRefresh({
        confirmInbound: async () => calls.push('confirm'),
        onConfirmed: async () => calls.push('confirmed'),
        refresh: async () => {
          calls.push('refresh')
          throw refreshError
        },
        onConfirmFailed: async () => calls.push('confirm-failed')
      }),
    refreshError
  )
  assert.deepEqual(calls, ['confirm', 'confirmed', 'refresh'])
})

test('inbound confirmation runs failure compensation only when confirmation fails', async () => {
  const { confirmInboundThenRefresh } = await import(
    '../../src/views/project/material/inbound/confirmInboundThenRefresh.mjs'
  )
  const confirmError = new Error('inbound confirmation failed')
  const calls = []

  await assert.rejects(
    () =>
      confirmInboundThenRefresh({
        confirmInbound: async () => {
          calls.push('confirm')
          throw confirmError
        },
        onConfirmed: async () => calls.push('confirmed'),
        refresh: async () => calls.push('refresh'),
        onConfirmFailed: async (error) => {
          assert.equal(error, confirmError)
          calls.push('confirm-failed')
        }
      }),
    confirmError
  )
  assert.deepEqual(calls, ['confirm', 'confirm-failed'])
})

test('inbound confirmation preserves the original Error when failure recovery also fails', async () => {
  const { confirmInboundThenRefresh } = await import(
    '../../src/views/project/material/inbound/confirmInboundThenRefresh.mjs'
  )
  const originalError = new Error('inbound confirmation failed')
  const recoveryError = new Error('inbound list recovery failed')
  let caughtError

  try {
    await confirmInboundThenRefresh({
      confirmInbound: async () => {
        throw originalError
      },
      onConfirmed: async () => undefined,
      refresh: async () => undefined,
      onConfirmFailed: async () => {
        throw recoveryError
      }
    })
  } catch (error) {
    caughtError = error
  }

  assert.strictEqual(caughtError, originalError)
  assert.strictEqual(caughtError.compensationError, recoveryError)
})

test('inbound confirmation wraps non-extensible or non-Error rejections without losing either cause', async () => {
  const { confirmInboundThenRefresh } = await import(
    '../../src/views/project/material/inbound/confirmInboundThenRefresh.mjs'
  )

  for (const originalError of [Object.freeze(new Error('frozen confirmation error')), 'rejected']) {
    const recoveryError = new Error('inbound list recovery failed')
    let caughtError

    try {
      await confirmInboundThenRefresh({
        confirmInbound: async () => {
          throw originalError
        },
        onConfirmed: async () => undefined,
        refresh: async () => undefined,
        onConfirmFailed: async () => {
          throw recoveryError
        }
      })
    } catch (error) {
      caughtError = error
    }

    assert.ok(caughtError instanceof Error)
    assert.notStrictEqual(caughtError, originalError)
    assert.strictEqual(caughtError.cause, originalError)
    assert.strictEqual(caughtError.compensationError, recoveryError)
  }
})

test('inbound page keeps helper wiring and exposes a recovery refresh failure', async () => {
  const source = await readPcFile('src/views/project/material/inbound/index.vue')
  const createBlock = readBlock(
    source,
    'const submitCreateAndConfirm = async () => {',
    '\nconst handleConfirm'
  )

  assertTokens(createBlock, [
    'await confirmInboundThenRefresh({',
    'onConfirmFailed: async () =>',
    '列表刷新失败，请手动刷新'
  ])
})

test('contract page supports metadata and order actions without contract financial totals', async () => {
  const source = await readPcFile('src/views/project/contract/index.vue')

  assertTokens(source, [
    'ProjectContractApi.getContractPage',
    'ProjectContractApi.getContract',
    'ProjectContractApi.createContract',
    'ProjectContractApi.updateContract',
    'ProjectContractApi.voidContract',
    'ProjectContractApi.bindContract',
    'ProjectContractApi.unbindContract',
    'ProjectContractApi.transferContract',
    'formData.contractNo.trim()',
    'reason.value.trim()',
    'router.push',
    'PROJECT_BASE_COMPONENT_PATH',
    'import.meta.glob',
    '订单档案页面尚未部署',
    'detailContract.value = undefined',
    'projectIds',
    '<UploadFile'
  ])
  assert.doesNotMatch(
    source,
    /<template v-if="detailContract\?\.status === 'active'">[\s\S]*?openAssociation\('unbind'/,
    'voided contracts must still allow existing orders to be unbound or transferred'
  )
  assert.match(source, /const loadDetail = async \(id: string\) => \{/)
  assert.match(source, /const openDetail = async \(id: string\) => \{/)
  assert.match(source, /const associationProjectId = ref<string>\(\)/)
  assert.match(source, /const targetContractId = ref<string>\(\)/)
  const editLoadBlock = readBlock(source, "const openForm = async (mode: 'create' | 'update', id?: string) => {", '\nconst retryEditLoad')
  assert.match(
    editLoadBlock,
    /formDialogVisible\.value = true[\s\S]*?await ProjectContractApi\.getContract\(editingId\.value\)[\s\S]*?formLoadError\.value = true/,
    'edit detail failure must keep the dialog visible with a retryable load error'
  )
  assert.doesNotMatch(
    source,
    /合同金额|成本|收入|回款|利润|contractAmount|costAmount|revenue|receiptAmount|profitRate|\bprofit\b/i
  )
})

test('acceptance records can only be generated from the acceptance application flow', async () => {
  const source = await readPcFile('src/views/project/quality/acceptance/index.vue')
  assert.doesNotMatch(source, /data-test="quality-acceptance-create"/)
  assert.doesNotMatch(source, /ProjectAcceptanceApi\.createAcceptance/)
  assert.match(source, /请先在“验收申请”创建并提交申请/)
})

test('acceptance application page owns result processing and rework validation', async () => {
  const source = await readPcFile('src/views/project/quality/acceptanceApplication/index.vue')
  assertTokens(source, [
    'processAcceptanceApplication',
    'qualifiedQty',
    'unqualifiedQty',
    'reworkRequirement',
    '存在不合格数量时必须填写问题描述'
  ])
})

test('qualified acceptance clears hidden rework details as soon as the quantity changes', async () => {
  const { clearReworkDetailsWhenQualified } = await import(
    '../../src/views/project/quality/acceptance/reworkDetails.mjs'
  )
  const formData = {
    unqualifiedQty: 2,
    reworkReason: '尺寸偏差',
    reworkRequirement: '返工后复检'
  }

  assert.equal(clearReworkDetailsWhenQualified(formData), false)
  assert.equal(formData.reworkReason, '尺寸偏差')
  assert.equal(formData.reworkRequirement, '返工后复检')

  formData.unqualifiedQty = 0
  assert.equal(clearReworkDetailsWhenQualified(formData), true)
  assert.equal(formData.reworkReason, '')
  assert.equal(formData.reworkRequirement, '')

  const source = await readPcFile('src/views/project/quality/acceptance/index.vue')
  assert.match(
    source,
    /watch\(\s*\(\)\s*=>\s*formData\.unqualifiedQty,[\s\S]*?clearReworkDetailsWhenQualified\(formData\)/,
    'the page must clear hidden rework values when unqualifiedQty changes, not only during submit'
  )
})

test('handover confirmations identify the review and state each workflow consequence', async () => {
  const source = await readPcFile('src/views/project/process/handover/index.vue')
  const approveBlock = readBlock(
    source,
    'const handleApprove = async (row: ProjectProcessHandoverVO) => {',
    '\nconst rejectDialogVisible'
  )
  const rejectBlock = readBlock(source, 'const submitReject = async () => {', '\nonMounted(getList)')

  assert.match(
    approveBlock,
    /confirmAction\([\s\S]*?\$\{row\.id\}[\s\S]*?(下一道工序|下序)[\s\S]*?\)/,
    'approve confirmation must identify the handover and explain that the next process is unlocked'
  )
  assert.match(approveBlock, /if \(!confirmed\) return[\s\S]*?approveHandover/)
  assert.match(
    rejectBlock,
    /confirmAction\([\s\S]*?\$\{rejectTarget\.value\.id\}[\s\S]*?退回上道工序[\s\S]*?\)/,
    'reject confirmation must identify the handover and explain that work returns upstream'
  )
  assert.match(rejectBlock, /if \(!confirmed\) return[\s\S]*?rejectHandover/)
})

test('inbound confirmations identify the order and inbound document before increasing stock', async () => {
  const source = await readPcFile('src/views/project/material/inbound/index.vue')
  const createBlock = readBlock(
    source,
    'const submitCreateAndConfirm = async () => {',
    '\nconst handleConfirm'
  )
  const rowConfirmBlock = readBlock(source, 'const handleConfirm = async (row:', '\nonMounted(getList)')
  const createRequestIndex = createBlock.indexOf('await ProjectProductInboundApi.createInbound(')
  const createConfirmation = createBlock.slice(createBlock.indexOf('await confirmAction('), createRequestIndex)
  const rowRequestIndex = rowConfirmBlock.indexOf('await ProjectProductInboundApi.confirmInbound(')
  const rowConfirmation = rowConfirmBlock.slice(
    rowConfirmBlock.indexOf('await confirmAction('),
    rowRequestIndex
  )

  assertTokens(createConfirmation, [
    '${projectId}',
    '${formData.inboundNo}',
    '增加库存',
    'if (!confirmed) return'
  ])
  assertTokens(rowConfirmation, [
    '${row.projectId}',
    '${row.inboundNo}',
    '增加库存',
    'if (!confirmed) return'
  ])
})

test('contract transfer confirmation names both the order and target contract', async () => {
  const source = await readPcFile('src/views/project/contract/index.vue')
  const submitBlock = readBlock(source, 'const submitAssociation = async () => {', '\nonMounted(getList)')
  const confirmStart = submitBlock.indexOf('const confirmed = await confirmAction(')
  const requestStart = submitBlock.indexOf('ProjectContractApi.transferContract(')
  const confirmationBlock = submitBlock.slice(confirmStart, requestStart)

  assertTokens(confirmationBlock, [
    '${projectId}',
    '${targetId}',
    'if (!confirmed) return'
  ])
  assert.match(confirmationBlock, /转移|移出/)
  assert.match(confirmationBlock, /目标合同|关联/)
  assert.ok(confirmStart < requestStart, 'transfer confirmation must precede the transfer API request')
  assertTokens(source, [
    'const projectId = normalizeLongId(associationProjectId.value)',
    'const targetId = associationMode.value === \'transfer\' ? normalizeLongId(targetContractId.value) : undefined'
  ])
})
