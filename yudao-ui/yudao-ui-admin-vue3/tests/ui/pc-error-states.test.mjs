import assert from 'node:assert/strict'
import { after, before, beforeEach, test } from 'node:test'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { readFile } from 'node:fs/promises'
import { createRequire } from 'node:module'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, nextTick } from 'vue'

const appRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const require = createRequire(import.meta.url)
const vuePath = require.resolve('vue')
const vueExportNames = Object.keys(require(vuePath)).filter(
  (name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default'
)
const vueBridgeSource = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExportNames.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')
const bareVueImportPattern = /(?:\bfrom\s+|\bimport\s*)['"]vue['"]/
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const pagePrefix = '\0pc-error-page:'
const virtualIds = {
  vue: '@pc-error-vue',
  dashboardApi: '@pc-error-dashboard-api',
  contractApi: '@pc-error-contract-api',
  userStore: '@pc-error-user-store',
  router: '@pc-error-router',
  formatTime: '@pc-error-format-time',
  confirmAction: '@pc-error-confirm-action',
  elementPlus: '@pc-error-element-plus',
  dashboardPanel: '@pc-error-dashboard-panel',
  metricCard: '@pc-error-metric-card'
}
const dashboardFile = path.join(appRoot, 'src/views/project/dashboard/index.vue')
const contractFile = path.join(appRoot, 'src/views/project/contract/index.vue')
const dashboardPageId = pagePrefix + dashboardFile
const contractPageId = pagePrefix + contractFile

const createDeferred = () => {
  let resolve
  let reject
  const promise = new Promise((resolvePromise, rejectPromise) => {
    resolve = resolvePromise
    reject = rejectPromise
  })
  return { promise, resolve, reject }
}

const compilePage = async (filename) => {
  let source = await readFile(filename, 'utf8')
  const normalizedFilename = filename.replaceAll('\\', '/')
  const autoImports = normalizedFilename.endsWith('/contract/index.vue')
    ? `import { ref, computed, reactive, nextTick, onMounted } from '${virtualIds.vue}'\nimport { useMessage } from '${virtualIds.elementPlus}'`
    : `import { ref, computed, reactive, nextTick, onMounted } from '${virtualIds.vue}'\nimport { useRouter } from '${virtualIds.router}'`
  source = source.replace('<script lang="ts" setup>', `<script lang="ts" setup>\n${autoImports}`)
  source = source
    .replaceAll("'@/api/project/dashboard'", `'${virtualIds.dashboardApi}'`)
    .replaceAll("'@/api/project/contract'", `'${virtualIds.contractApi}'`)
    .replaceAll("'@/store/modules/user'", `'${virtualIds.userStore}'`)
    .replaceAll("'vue-router'", `'${virtualIds.router}'`)
    .replaceAll("'@/utils/formatTime'", `'${virtualIds.formatTime}'`)
    .replaceAll(
      "'@/views/project/shared/confirmProjectAction.mjs'",
      `'${virtualIds.confirmAction}'`
    )
    .replaceAll("'./components/DashboardPanel.vue'", `'${virtualIds.dashboardPanel}'`)
    .replaceAll("'./components/MetricCard.vue'", `'${virtualIds.metricCard}'`)
    .replaceAll("'./chartOptions'", "'/src/views/project/dashboard/chartOptions.ts'")
    .replaceAll("'./dashboardFormat.mjs'", "'/src/views/project/dashboard/dashboardFormat.mjs'")
  const descriptor = compiler.parse(source, { filename }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: filename })
  let script = scriptResult.content
  script = compiler.rewriteDefault(script, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename,
    id: filename,
    ssr: false,
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  const compiled = ts.transpileModule(
    `${script}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
    {
      compilerOptions: {
        module: ts.ModuleKind.ESNext,
        target: ts.ScriptTarget.ESNext
      }
    }
  ).outputText
  return compiled.replaceAll("'vue'", `'${virtualIds.vue}'`).replaceAll('"vue"', `"${virtualIds.vue}"`)
}

const virtualPlugin = {
  name: 'pc-error-state-test-virtuals',
  resolveId(id, importer) {
    if (Object.values(virtualIds).includes(id)) return id
    if (id.includes('api/project/dashboard')) return virtualIds.dashboardApi
    if (id.includes('api/project/contract')) return virtualIds.contractApi
    if (id.includes('store/modules/user')) return virtualIds.userStore
    if (id === 'vue-router') return virtualIds.router
    if (id === 'element-plus') return virtualIds.elementPlus
    if (id.includes('utils/formatTime')) return virtualIds.formatTime
    if (id.includes('confirmProjectAction')) return virtualIds.confirmAction
    if (id.endsWith('/components/DashboardPanel.vue')) return virtualIds.dashboardPanel
    if (id.endsWith('/components/MetricCard.vue')) return virtualIds.metricCard
    if (id === dashboardFile || id === dashboardPageId) return dashboardPageId
    if (id === contractFile || id === contractPageId) return contractPageId
    if (id.startsWith(pagePrefix)) return id
    if (id.endsWith('.vue')) {
      if (id.startsWith('/')) return pagePrefix + path.join(appRoot, id.slice(1))
      if (importer?.startsWith(pagePrefix)) {
        return pagePrefix + path.resolve(path.dirname(importer.slice(pagePrefix.length)), id)
      }
    }
    return undefined
  },
  transform(code, id) {
    if ((id.startsWith(pagePrefix) || Object.values(virtualIds).includes(id)) && bareVueImportPattern.test(code)) {
      throw new Error(`Bare Vue import escaped the fixture bridge: ${id}`)
    }
    if (id.endsWith('/src/views/project/dashboard/chartOptions.ts')) {
      return code.replaceAll("'@/api/project/dashboard'", `'${virtualIds.dashboardApi}'`)
    }
    return undefined
  },
  async load(id) {
    if (id === virtualIds.vue) return vueBridgeSource
    if (id === virtualIds.dashboardApi) {
      return `export const ProjectDashboardApi = {
        getSummary: () => globalThis.__pcDashboardApi.summary(),
        getProjectStatus: () => globalThis.__pcDashboardApi.status(),
        getProjectRank: () => globalThis.__pcDashboardApi.rank(),
        getReceiptTrend: () => globalThis.__pcDashboardApi.receipt(),
        getWarningList: () => globalThis.__pcDashboardApi.warning(),
        getOverdueProjects: () => globalThis.__pcDashboardApi.overdue(),
        getCostStructure: () => globalThis.__pcDashboardApi.cost()
      }`
    }
    if (id === virtualIds.contractApi) {
      return `export const ProjectContractApi = {
        getContractPage: () => globalThis.__pcContractApi.page(),
        getContract: (id) => globalThis.__pcContractApi.detail(id)
      }`
    }
    if (id === virtualIds.userStore) {
      return `export const useUserStore = () => ({
        getPermissions: new Set(['*:*:*']),
        getRoles: []
      })`
    }
    if (id === virtualIds.router) return `export const useRouter = () => ({ hasRoute: () => false, push() {} })`
    if (id === virtualIds.formatTime) return `export const dateFormatter = () => ''`
    if (id === virtualIds.confirmAction)
      return `export const confirmProjectAction = async () => true`
    if (id === virtualIds.elementPlus) {
      return `export const useMessage = () => ({
        confirm() {},
        warning() {},
        success() {}
      })`
    }
    if (id === virtualIds.dashboardPanel) {
      return `import { defineComponent, h } from '${virtualIds.vue}'
      export default defineComponent({
        props: ['title', 'loading', 'empty', 'emptyText'],
        setup(props, context) {
          return () => h('section', { class: 'dashboard-panel' }, [
            h('h2', props.title),
            props.loading ? h('span', '正在更新') : props.empty ? h('span', props.emptyText) : context.slots.default?.()
          ])
        }
      })`
    }
    if (id === virtualIds.metricCard) {
      return `import { defineComponent, h } from '${virtualIds.vue}'
      export default defineComponent({
        props: ['label', 'value', 'note'],
        setup(props) {
          return () => h('article', { class: 'metric-card' }, [
            h('span', props.label),
            h('strong', String(props.value)),
            h('p', props.note)
          ])
        }
      })`
    }
    if (id.startsWith(pagePrefix)) return compilePage(id.slice(pagePrefix.length))
    return undefined
  }
}

const hostOperations = {
  patchProp(element, key, _previous, next) {
    element.props[key] = next
  },
  insert(element, parent) {
    element.parent = parent
    parent.children.push(element)
  },
  remove(element) {
    if (element.parent)
      element.parent.children = element.parent.children.filter((child) => child !== element)
  },
  createElement(type) {
    return { type, props: {}, children: [], parent: null }
  },
  createText(text) {
    return { type: '#text', text: String(text), children: [], parent: null }
  },
  createComment(text) {
    return { type: '#comment', text, children: [], parent: null }
  },
  setText(node, text) {
    node.text = String(text)
  },
  setElementText(element, text) {
    element.text = String(text)
  },
  parentNode(element) {
    return element.parent
  },
  nextSibling() {
    return null
  },
  querySelector() {
    return null
  },
  setScopeId() {},
  cloneNode(element) {
    return { ...element }
  },
  insertStaticContent() {
    return []
  }
}

const GenericStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => h('div', context.attrs, context.slots.default?.())
  }
})

const ButtonStub = defineComponent({
  inheritAttrs: false,
  props: { disabled: Boolean, loading: Boolean },
  setup(props, context) {
    return () =>
      h(
        'button',
        {
          ...context.attrs,
          disabled: props.disabled,
          onClick: context.attrs.onClick
        },
        context.slots.default?.()
      )
  }
})

const collectText = (node) => {
  const text = []
  const walk = (current) => {
    if (current.text) text.push(current.text)
    for (const child of current.children || []) walk(child)
  }
  walk(node)
  return text.join(' ')
}

const findNodes = (node, predicate) => {
  const matches = []
  const walk = (current) => {
    if (predicate(current)) matches.push(current)
    for (const child of current.children || []) walk(child)
  }
  walk(node)
  return matches
}

const trigger = (node) => {
  if (node.props.disabled) return false
  const handler = node.props.onClick
  if (Array.isArray(handler)) handler.forEach((callback) => callback())
  else if (typeof handler === 'function') handler()
  return true
}

const flush = async () => {
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
}

let server
let renderer
let dashboardPage
let contractPage

const mountPage = (page) => {
  const app = renderer.createApp(page)
  for (const name of [
    'ContentWrap',
    'Dialog',
    'Pagination',
    'UploadFile',
    'Icon',
    'Echart',
    'ElAlert',
    'ElTable',
    'ElTableColumn',
    'ElForm',
    'ElFormItem',
    'ElInput',
    'ElSelect',
    'ElOption',
    'ElDescriptions',
    'ElDescriptionsItem',
    'ElLink',
    'ElInputNumber',
    'ElSkeleton',
    'ElTag'
  ]) {
    app.component(name, GenericStub)
  }
  app.component('ElButton', ButtonStub)
  app.component('el-button', ButtonStub)
  app.config.errorHandler = () => {}
  app.directive('loading', {})
  app.directive('hasPermi', {})
  const root = { type: 'root', props: {}, children: [], parent: null }
  const vm = app.mount(root)
  return { app, root, vm }
}

before(async () => {
  server = await createServer({
    appType: 'custom',
    configFile: false,
    mode: 'test',
    plugins: [virtualPlugin],
    root: appRoot,
    resolve: {
      alias: {
        '@': path.join(appRoot, 'src'),
        '/src': path.join(appRoot, 'src')
      }
    },
    server: { middlewareMode: true },
    optimizeDeps: { noDiscovery: true }
  })
  dashboardPage = (await server.ssrLoadModule(dashboardPageId)).default
  contractPage = (await server.ssrLoadModule(contractPageId)).default
  renderer = createRenderer(hostOperations)
})

beforeEach(() => {
  globalThis.__pcDashboardApi = undefined
  globalThis.__pcContractApi = undefined
})

after(async () => {
  await server.close()
})

test('dashboard summary failure does not render metric zero and keeps successful sections visible', async () => {
  globalThis.__pcDashboardApi = {
    summary: () => Promise.reject(new Error('summary failed')),
    status: () => Promise.resolve({ statusDistributionList: [{ status: 'active', count: 1 }] }),
    rank: () => Promise.resolve({ rankList: [] }),
    receipt: () => Promise.resolve({ totalReceiptAmount: 0, trendList: [] }),
    warning: () => Promise.resolve({ warningList: [] }),
    overdue: () => Promise.resolve({ overdueProjectList: [] }),
    cost: () => Promise.resolve({ costTypeStructureList: [] })
  }

  const mounted = mountPage(dashboardPage)
  await flush()

  const text = collectText(mounted.root)
  assert.equal(findNodes(mounted.root, (node) => node.props?.class === 'metric-card').length, 0)
  assert.match(text, /经营概览暂未更新/)
  assert.match(text, /项目状态/)
  assert.doesNotMatch(text, /¥0/)
})

test('dashboard success keeps every metric card as a direct child of the grid', async () => {
  globalThis.__pcDashboardApi = {
    summary: () => Promise.resolve({ projectCount: 4, totalContractAmount: 100 }),
    status: () => Promise.resolve({ statusDistributionList: [] }),
    rank: () => Promise.resolve({ rankList: [] }),
    receipt: () => Promise.resolve({ totalReceiptAmount: 0, trendList: [] }),
    warning: () => Promise.resolve({ warningList: [] }),
    overdue: () => Promise.resolve({ overdueProjectList: [] }),
    cost: () => Promise.resolve({ costTypeStructureList: [] })
  }

  const mounted = mountPage(dashboardPage)
  await flush()

  const metricGrid = findNodes(mounted.root, (node) => node.props?.class === 'metric-grid')[0]
  const metricCards = findNodes(mounted.root, (node) => node.props?.class === 'metric-card')
  assert.ok(metricGrid)
  assert.equal(metricCards.length, 4)
  assert.ok(metricCards.every((card) => card.parent === metricGrid))
})

test('dashboard summary retry is available and duplicate retry stays mutually exclusive', async () => {
  let summaryCalls = 0
  const first = createDeferred()
  globalThis.__pcDashboardApi = {
    summary: () => {
      summaryCalls += 1
      return summaryCalls === 1 ? first.promise : Promise.resolve({ projectCount: 3 })
    },
    status: () => Promise.resolve({ statusDistributionList: [] }),
    rank: () => Promise.resolve({ rankList: [] }),
    receipt: () => Promise.resolve({ totalReceiptAmount: 0, trendList: [] }),
    warning: () => Promise.resolve({ warningList: [] }),
    overdue: () => Promise.resolve({ overdueProjectList: [] }),
    cost: () => Promise.resolve({ costTypeStructureList: [] })
  }

  const mounted = mountPage(dashboardPage)
  const state = mounted.vm.$.setupState
  await flush()
  assert.equal(summaryCalls, 1)
  first.reject(new Error('summary failed'))
  await flush()

  const retry = findNodes(mounted.root, (node) => collectText(node) === '重试经营概览')[0]
  assert.ok(retry)
  trigger(retry)
  await state.loadSummary()
  assert.equal(summaryCalls, 2)
  await flush()
  assert.match(collectText(mounted.root), /项目总数 3/)
})

test('contract list failure is persistent, distinct from empty data, and can retry without unhandled rejection', async () => {
  let pageCalls = 0
  globalThis.__pcContractApi = {
    page: () => {
      pageCalls += 1
      return pageCalls === 1
        ? Promise.reject(new Error('contract list failed'))
        : Promise.resolve({
            list: [{ id: 1, contractNo: 'C-1', status: 'active', projectIds: [] }],
            total: 1
          })
    },
    detail: () => Promise.resolve({})
  }

  const mounted = mountPage(contractPage)
  const state = mounted.vm.$.setupState
  await flush()
  assert.match(collectText(mounted.root), /合同列表加载失败/)
  assert.equal(state.list.length, 0)

  const retry = findNodes(mounted.root, (node) => collectText(node) === '重试列表')[0]
  assert.ok(retry)
  trigger(retry)
  await flush()
  assert.equal(pageCalls, 2)
  assert.equal(state.list[0].contractNo, 'C-1')
  assert.doesNotMatch(collectText(mounted.root), /合同列表加载失败/)
})

test('contract list refresh failure keeps existing rows and exposes retry state', async () => {
  let pageCalls = 0
  globalThis.__pcContractApi = {
    page: () => {
      pageCalls += 1
      return pageCalls === 1
        ? Promise.resolve({
            list: [{ id: 1, contractNo: 'C-1', status: 'active', projectIds: [] }],
            total: 1
          })
        : Promise.reject(new Error('refresh failed'))
    },
    detail: () => Promise.resolve({})
  }

  const mounted = mountPage(contractPage)
  const state = mounted.vm.$.setupState
  await flush()
  await assert.doesNotReject(() => state.getList())
  await flush()

  assert.equal(pageCalls, 2)
  assert.equal(state.list[0].contractNo, 'C-1')
  assert.match(collectText(mounted.root), /合同列表加载失败/)
})

test('contract detail failure opens a persistent retry state and preserves usable detail data on refresh failure', async () => {
  let detailCalls = 0
  const contract = { id: 1, contractNo: 'C-1', status: 'active', projectIds: [] }
  globalThis.__pcContractApi = {
    page: () => Promise.resolve({ list: [], total: 0 }),
    detail: () => {
      detailCalls += 1
      return detailCalls === 1
        ? Promise.reject(new Error('initial detail failed'))
        : detailCalls === 2
          ? Promise.resolve(contract)
          : Promise.reject(new Error('detail refresh failed'))
    }
  }

  const mounted = mountPage(contractPage)
  const state = mounted.vm.$.setupState
  await flush()
  await state.openDetail(1)
  assert.equal(state.detailContract, undefined)
  assert.match(collectText(mounted.root), /合同详情加载失败/)
  const retry = findNodes(mounted.root, (node) => collectText(node) === '重试详情')[0]
  assert.ok(retry)
  trigger(retry)
  await flush()
  assert.equal(state.detailContract.id, 1)

  await assert.doesNotReject(() => state.loadDetail(1))
  await flush()
  assert.equal(state.detailContract.id, 1)
  assert.match(collectText(mounted.root), /合同详情加载失败/)
  assert.equal(state.detailLoading, false)
})
