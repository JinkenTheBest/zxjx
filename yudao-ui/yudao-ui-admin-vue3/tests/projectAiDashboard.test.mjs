import assert from 'node:assert/strict'
import { existsSync } from 'node:fs'
import { readFile } from 'node:fs/promises'
import { createRequire } from 'node:module'
import path from 'node:path'
import { test } from 'node:test'
import { fileURLToPath } from 'node:url'
import { filterBusinessMenus } from '../src/store/modules/businessMenu.mjs'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const pageFile = path.join(root, 'src/views/project/ai/dashboard.vue')
const apiFile = path.join(root, 'src/api/project/ai/dashboard.ts')
const stateFile = path.join(root, 'src/views/project/ai/dashboardState.mjs')

test('AI dashboard has an independent real SFC and the four approved API calls', async () => {
  assert.equal(existsSync(pageFile), true, 'dashboard SFC is required')
  assert.equal(existsSync(apiFile), true, 'dashboard API module is required')
  const [page, api, state] = await Promise.all([
    readFile(pageFile, 'utf8'),
    readFile(apiFile, 'utf8'),
    readFile(stateFile, 'utf8')
  ])

  for (const section of ['项目经营摘要', '成本风险提醒', '库存预警分析', '费用异常提示', '管理建议']) {
    assert.match(state, new RegExp(section))
  }
  for (const endpoint of [
    '/project/ai/dashboard/latest',
    '/project/ai/dashboard/refresh',
    '/project/ai/dashboard/run/get',
    '/project/ai/dashboard/source/page'
  ]) {
    assert.match(api, new RegExp(endpoint.replaceAll('/', '\\/')))
  }
  assert.doesNotMatch(page, /project:ai:query/)
  assert.match(page, /project:ai:analyze/)
  assert.doesNotMatch(page, /project:ai-dashboard:(query|refresh)/)
  assert.match(page, /仅供辅助分析，不替代人工判断/)
  assert.doesNotMatch(page, /提交|审批|调库存|自然语言问答/)
})

test('existing Qwen credential page remains the independent credential entry', async () => {
  const credentialPage = await readFile(path.join(root, 'src/views/project/ai/index.vue'), 'utf8')
  assert.match(credentialPage, /Qwen 凭据配置/)
  assert.doesNotMatch(credentialPage, /项目经营摘要/)
})

test('AI dashboard SFC compiles with the real Vue compiler', async () => {
  const source = await readFile(pageFile, 'utf8')
  const descriptor = compiler.parse(source, { filename: pageFile }).descriptor
  const script = compiler.compileScript(descriptor, { id: pageFile, genDefaultAs: '__sfc_main' })
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: pageFile,
    id: pageFile,
    compilerOptions: { bindingMetadata: script.bindings }
  })
  assert.deepEqual(template.errors, [])
  assert.match(script.content, /ProjectAiDashboardApi/)
})

test('AI dashboard menu is independently retained only with the formal query permission', () => {
  const routes = [{
    id: 'project-root',
    path: '/project',
    children: [{
      id: 'ai-dashboard',
      path: 'ai/dashboard',
      component: 'project/ai/dashboard',
      componentName: 'ProjectAiDashboard',
      visible: true
    }]
  }]

  const permitted = filterBusinessMenus(routes, new Set(['project:ai:query']))
  const analysisGroup = permitted[0]?.children.find((group) => group.name === 'AI辅助分析')
  assert.equal(analysisGroup?.children[0]?.component, 'project/ai/dashboard')
  assert.equal(analysisGroup?.children[0]?.name, 'AI辅助分析')

  const denied = filterBusinessMenus(routes, new Set())
  assert.equal(Boolean(denied[0]?.children?.some((group) => group.name === 'AI辅助分析')), false)
})
