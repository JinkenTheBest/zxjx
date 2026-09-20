import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { dirname, resolve } from 'node:path'
import test from 'node:test'
import { createServer } from 'vite'
import { fileURLToPath, pathToFileURL } from 'node:url'

const pcRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../..')

const readPcFile = (relativePath) => readFile(resolve(pcRoot, relativePath), 'utf8')
const importPcFile = (relativePath) => import(pathToFileURL(resolve(pcRoot, relativePath)).href)

const createDeferred = () => {
  let resolvePromise
  const promise = new Promise((resolve) => {
    resolvePromise = resolve
  })
  return { promise, resolve: resolvePromise }
}

const assertTokens = (source, tokens) => {
  for (const token of tokens) {
    assert.ok(source.includes(token), `missing token: ${token}`)
  }
}

test('document support APIs use only the real preview and attachment contracts', async () => {
  const printApi = await readPcFile('src/api/project/printTemplate/index.ts')
  const attachmentApi = await readPcFile('src/api/project/attachment/index.ts')

  assertTokens(printApi, [
    'ProjectPrintPreviewVO',
    'fields: Record<string, unknown>',
    'labels: Record<string, string>',
    'ProjectPrintApi',
    'preview:',
    "url: '/project/print-template/preview', params: { objectCode, bizId }"
  ])
  assert.doesNotMatch(printApi, /request\.(post|put|delete|download)/)

  assertTokens(attachmentApi, [
    'ProjectAttachmentCreateReqVO',
    'ProjectAttachmentVO',
    'ProjectAttachmentApi',
    "url: '/project/attachment/list', params: { objectCode, bizId }",
    "url: '/project/attachment/create', data",
    "request.delete<boolean>",
    "url: '/project/attachment/delete', params: { id, reason }"
  ])
  assert.match(attachmentApi, /list:[\s\S]*?request\.get/)
  assert.match(attachmentApi, /create:[\s\S]*?request\.post/)
  assert.match(attachmentApi, /delete:[\s\S]*?request\.delete/)
})

test('print API preserves a high Long bizId in the real Vite-loaded request', async () => {
  const axiosId = '\0pc-document-support-axios'
  const requests = []
  const plugin = {
    name: 'pc-document-support-axios-double',
    enforce: 'pre',
    resolveId(id) {
      if (id === '@/config/axios') return axiosId
      if (id === axiosId) return axiosId
      return undefined
    },
    load(id) {
      if (id === axiosId) {
        return `export default { get: async (config) => { globalThis.__documentSupportRequests.push(config); return {} } }`
      }
      return undefined
    }
  }
  globalThis.__documentSupportRequests = requests
  const server = await createServer({
    root: pcRoot,
    appType: 'custom',
    configFile: false,
    plugins: [plugin],
    server: { middlewareMode: true },
    optimizeDeps: { noDiscovery: true }
  })
  try {
    const { ProjectPrintApi } = await server.ssrLoadModule('/src/api/project/printTemplate/index.ts')
    await ProjectPrintApi.preview('project_product_outbound', '9007199254740993')
  } finally {
    await server.close()
  }
  assert.deepEqual(requests, [{
    url: '/project/print-template/preview',
    params: { objectCode: 'project_product_outbound', bizId: '9007199254740993' }
  }])
})

test('UploadFile keeps its existing model update and emits real raw-file metadata after success', async () => {
  const source = await readPcFile('src/components/UploadFile/src/UploadFile.vue')

  assertTokens(source, [
    'interface UploadedFileMetadata',
    'url: string',
    'name: string',
    'type: string',
    'size: number',
    "'update:modelValue': [value: string | string[]]",
    'uploaded: [file: UploadedFileMetadata]',
    "import { getUploadResponseData } from './uploadResponse.mjs'",
    'getUploadResponseData(item.response) === res.data',
    'if (index >= 0) fileList.value.splice(index, 1)',
    'handleFileSuccess:',
    '(res: any, uploadFile)',
    'const rawFile = uploadFile.raw',
    "emit('uploaded', {",
    'url: res.data',
    'name: rawFile.name',
    'type: rawFile.type',
    'size: rawFile.size',
    "emit('update:modelValue', result)"
  ])
  assert.doesNotMatch(source, /ref="uploadRef"|UploadInstance|const uploadRef/)
  const emittedMetadata = source.slice(source.indexOf("emit('uploaded'"), source.indexOf('})', source.indexOf("emit('uploaded'")) + 2)
  assert.doesNotMatch(emittedMetadata, /name:\s*res\.data|type:\s*['\"]application\/octet-stream|size:\s*0/)
})

test('upload response helper reads data only from a non-null object', async () => {
  const { getUploadResponseData } = await importPcFile(
    'src/components/UploadFile/src/uploadResponse.mjs'
  )

  assert.equal(getUploadResponseData({ data: 'https://files.example.com/a.pdf' }), 'https://files.example.com/a.pdf')
  assert.equal(getUploadResponseData({ data: 7 }), undefined)
  assert.equal(getUploadResponseData({}), undefined)
  assert.equal(getUploadResponseData(null), undefined)
  assert.equal(getUploadResponseData(undefined), undefined)
  assert.equal(getUploadResponseData('primitive response'), undefined)
  assert.equal(getUploadResponseData(17), undefined)
})

test('print dialog renders structured labels and fields with retry and latest-request protection', async () => {
  const source = await readPcFile('src/views/project/shared/ProjectPrintPreviewDialog.vue')

  assertTokens(source, [
    "defineOptions({ name: 'ProjectPrintPreviewDialog' })",
    'objectCode: string',
    'bizId: string | number',
    'ProjectPrintApi.preview',
    'preview.value!.labels[key] || key',
    'preview.value.fields',
    'v-loading="loading"',
    'v-if="errorMessage"',
    '@click="loadPreview"',
    'empty-text="暂无可预览字段"',
    'latestRequestId',
    'requestId !== latestRequestId',
    'defineExpose({ open })'
  ])
  assert.doesNotMatch(source, /v-html|\.html\b|request\.download|下载|生成 PDF|router\.(push|replace)/i)
})

test('attachment panel binds an explicit business object and exposes guarded create and reasoned delete', async () => {
  const source = await readPcFile('src/views/project/shared/ProjectAttachmentPanel.vue')

  assertTokens(source, [
    "defineOptions({ name: 'ProjectAttachmentPanel' })",
    'objectCode: string',
    'bizId: string | number',
    '<UploadFile',
    'fileName',
    'type: string',
    'size: number',
    '选择文件后会显示文件名和文件格式，并与当前业务记录关联。',
    '@uploaded="handleUploaded"',
    'createProjectAttachmentPayload',
    'uploadedFile.value',
    'ProjectAttachmentApi.list',
    'ProjectAttachmentApi.create',
    'ProjectAttachmentApi.delete',
    "createAttachmentListSession",
    "const listSession = createAttachmentListSession()",
    "listSession.start(() =>",
    'attachments.value = []',
    'listSession.runIfLatest(requestId,',
    "v-hasPermi=\"['project:attachment:create']\"",
    "v-hasPermi=\"['project:attachment:delete']\"",
    'deleteProjectAttachment',
    'v-loading="loading"',
    'v-if="errorMessage"',
    '@click="retryLoadAttachments"',
    'const retryLoadAttachments = () => void loadAttachments()',
    'empty-text="暂无附件"',
    ':loading="createLoading"',
    ':disabled="!uploadedFile || !uploadedFile.type || createLoading"'
  ])
  const template = source.slice(0, source.indexOf('<script'))
  assert.match(template, /<UploadFile[\s\S]*:is-show-tip="false"/)
  assert.match(source, /\.project-attachment-panel__file-meta[\s\S]*grid-template-columns: repeat\(3, minmax\(0, 1fr\)\)/)
  assert.doesNotMatch(template, /文件大小|MB|MIME|字节|浏览器未提供/)
  assert.doesNotMatch(source, /v-model="formData\.(fileName|fileType|fileSize)"/)
  assert.doesNotMatch(source, /请按文件实际信息填写/)
  assert.doesNotMatch(source, /router\.(push|replace)/)
  assert.doesNotMatch(source, /latestListRequestId/)
})

test('attachment list session clears old rows and prevents an older response from refilling them', async () => {
  const { createAttachmentListSession } = await importPcFile(
    'src/views/project/shared/projectAttachmentListSession.mjs'
  )
  const session = createAttachmentListSession()
  const state = { attachments: [{ id: 1, objectCode: 'old' }] }
  const older = createDeferred()
  const latest = createDeferred()

  const load = async (request) => {
    const requestId = session.start(() => {
      state.attachments = []
    })
    const rows = await request.promise
    session.runIfLatest(requestId, () => {
      state.attachments = rows
    })
  }

  const olderLoad = load(older)
  assert.deepEqual(state.attachments, [])
  const latestLoad = load(latest)
  assert.deepEqual(state.attachments, [])

  older.resolve([{ id: 2, objectCode: 'old' }])
  await olderLoad
  assert.deepEqual(state.attachments, [])

  latest.resolve([{ id: 3, objectCode: 'latest' }])
  await latestLoad
  assert.deepEqual(state.attachments, [{ id: 3, objectCode: 'latest' }])
})

test('attachment create payload uses the uploaded raw-file metadata without URL inference', async () => {
  const { createProjectAttachmentPayload } = await importPcFile(
    'src/views/project/shared/projectAttachmentActions.mjs'
  )
  const uploadedFile = Object.freeze({
    url: 'https://files.example.com/storage/opaque-object-id',
    name: '客户签收原件.pdf',
    type: 'application/pdf',
    size: 48201
  })

  const payload = createProjectAttachmentPayload({
    objectCode: 'delivery_signoff',
    bizId: 18,
    uploadedFile,
    remark: '  客户回传  '
  })

  assert.deepEqual(payload, {
    objectCode: 'delivery_signoff',
    bizId: 18,
    fileName: uploadedFile.name,
    fileUrl: uploadedFile.url,
    fileType: uploadedFile.type,
    fileSize: uploadedFile.size,
    remark: '客户回传'
  })
  assert.notEqual(payload.fileName, 'opaque-object-id')
  assert.throws(
    () =>
      createProjectAttachmentPayload({
        objectCode: 'delivery_signoff',
        bizId: 18,
        uploadedFile: { ...uploadedFile, type: '' }
      }),
    /上传文件缺少 MIME 类型/
  )
})

test('attachment delete action trims the reason, names the file, cancels safely and refreshes only after success', async () => {
  const { deleteProjectAttachment, normalizeAttachmentDeleteReason } = await importPcFile(
    'src/views/project/shared/projectAttachmentActions.mjs'
  )

  assert.equal(normalizeAttachmentDeleteReason('  重复上传  '), '重复上传')
  assert.throws(() => normalizeAttachmentDeleteReason(' \u3000 '), /删除原因不能为空/)
  assert.throws(() => normalizeAttachmentDeleteReason('x'.repeat(501)), /删除原因不能超过 500 个字符/)

  const cancelledEvents = []
  const cancelled = await deleteProjectAttachment({
    attachment: { id: 7, fileName: '装箱照片.jpg' },
    prompt: async (content) => {
      assert.match(content, /装箱照片\.jpg/)
      throw 'cancel'
    },
    remove: async () => cancelledEvents.push('remove'),
    afterDelete: async () => cancelledEvents.push('refresh')
  })
  assert.equal(cancelled, false)
  assert.deepEqual(cancelledEvents, [])

  const successEvents = []
  const deleted = await deleteProjectAttachment({
    attachment: { id: 8, fileName: '签收单.pdf' },
    prompt: async (content) => {
      assert.match(content, /签收单\.pdf/)
      return { value: '  客户重新签署  ' }
    },
    remove: async (id, reason) => {
      successEvents.push(['remove', id, reason])
      return true
    },
    afterDelete: async () => successEvents.push(['refresh'])
  })
  assert.equal(deleted, true)
  assert.deepEqual(successEvents, [
    ['remove', 8, '客户重新签署'],
    ['refresh']
  ])

  for (const rejectedResult of [false, undefined, null]) {
    const rejectedEvents = []
    await assert.rejects(
      deleteProjectAttachment({
        attachment: { id: 10, fileName: '未删除附件.pdf' },
        prompt: async () => ({ value: '清理错误记录' }),
        remove: async () => rejectedResult,
        afterDelete: async () => rejectedEvents.push('unexpected refresh')
      }),
      /后端未确认删除结果/
    )
    assert.deepEqual(rejectedEvents, [])
  }

  const requestError = new Error('delete failed')
  const failureEvents = []
  await assert.rejects(
    deleteProjectAttachment({
      attachment: { id: 9, fileName: '错误附件.txt' },
      prompt: async () => ({ value: '录入错误' }),
      remove: async () => {
        throw requestError
      },
      afterDelete: async () => failureEvents.push('unexpected refresh')
    }),
    requestError
  )
  assert.deepEqual(failureEvents, [])
})
