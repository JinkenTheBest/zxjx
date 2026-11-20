import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { test } from 'node:test'
import { fileURLToPath } from 'node:url'
import path from 'node:path'
import { createRequire } from 'node:module'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, nextTick } from 'vue'

import {
  getBusinessErrorMessage,
  getSessionExpiredMessage,
  isTechnicalMessage
} from '../../src/config/axios/businessError.mjs'
import {
  formatMoney,
  formatPercent,
  getStatusLabel,
  getWarningLabel
} from '../../src/views/project/dashboard/dashboardFormat.mjs'
import {
  filterBusinessMenuRecords,
  filterBusinessMenuRecordsByQuery,
  filterBusinessMenus,
  mergeManagedMenuIds
} from '../../src/store/modules/businessMenu.mjs'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const read = (file) => readFile(path.join(root, file), 'utf8')
const templateOf = (source) => source.match(/<template>([\s\S]*?)<\/template>/)?.[1] || ''

const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const vuePath = require.resolve('vue')
const vueExportNames = Object.keys(require(vuePath)).filter((name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default')
const vueBridgeSource = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExportNames.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')
const roleFormId = '\0pc-role-assign-form'
const roleFormVirtualIds = {
  vue: '@pc-role-vue',
  roleApi: '@pc-role-api',
  menuApi: '@pc-role-menu-api',
  permissionApi: '@pc-role-permission-api',
  tree: '@pc-role-tree',
  businessMenu: '@pc-role-business-menu',
  i18n: '@pc-role-i18n',
  elementPlus: '@pc-role-element-plus'
}

const compileRoleForm = async () => {
  let source = await read('src/views/system/role/RoleAssignMenuForm.vue')
  source = source.replace('<script lang="ts" setup>', `<script lang="ts" setup>\nimport { ref, reactive } from '${roleFormVirtualIds.vue}'\nimport { useI18n } from '${roleFormVirtualIds.i18n}'\nimport { useMessage } from '${roleFormVirtualIds.elementPlus}'`)
  source = source
    .replaceAll("'@/utils/tree'", `'${roleFormVirtualIds.tree}'`)
    .replaceAll("'@/api/system/role'", `'${roleFormVirtualIds.roleApi}'`)
    .replaceAll("'@/api/system/menu'", `'${roleFormVirtualIds.menuApi}'`)
    .replaceAll("'@/api/system/permission'", `'${roleFormVirtualIds.permissionApi}'`)
    .replaceAll("'@/store/modules/businessMenu.mjs'", `'${roleFormVirtualIds.businessMenu}'`)
  const descriptor = compiler.parse(source, { filename: 'RoleAssignMenuForm.vue' }).descriptor
  const script = compiler.compileScript(descriptor, { id: 'RoleAssignMenuForm.vue' })
  const scriptContent = compiler.rewriteDefault(script.content, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: 'RoleAssignMenuForm.vue',
    id: 'RoleAssignMenuForm.vue',
    ssr: false,
    compilerOptions: { bindingMetadata: script.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return ts.transpileModule(
    `${scriptContent}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
    { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
  ).outputText.replaceAll("'vue'", `'${roleFormVirtualIds.vue}'`).replaceAll('"vue"', `"${roleFormVirtualIds.vue}"`)
}

const roleFormPlugin = {
  name: 'pc-role-form-test-virtuals',
  resolveId(id) {
    if (id === roleFormId || Object.values(roleFormVirtualIds).includes(id)) return id
    return undefined
  },
  async load(id) {
    if (id === roleFormId) return compileRoleForm()
    if (id === roleFormVirtualIds.vue) return vueBridgeSource
    if (id === roleFormVirtualIds.i18n) return `export const useI18n = () => ({ t: (key) => key })`
    if (id === roleFormVirtualIds.elementPlus) return `export const useMessage = () => globalThis.__pcRoleMessages`
    if (id === roleFormVirtualIds.roleApi) return `export const RoleApiMarker = 'role-api'`
    if (id === roleFormVirtualIds.menuApi) return `export const getMenuList = () => globalThis.__pcRoleApi.menus()`
    if (id === roleFormVirtualIds.permissionApi) return `export const getRoleMenuList = (id) => globalThis.__pcRoleApi.roleMenus(id)\nexport const assignRoleMenu = (data) => globalThis.__pcRoleApi.assign(data)`
    if (id === roleFormVirtualIds.tree) return `export const defaultProps = {}\nexport const handleTree = (menus) => menus`
    if (id === roleFormVirtualIds.businessMenu) return `export const filterBusinessMenuRecords = (menus) => menus\nexport const mergeManagedMenuIds = (original, manageable, selected) => globalThis.__pcRoleApi.merge(original, manageable, selected)`
    return undefined
  }
}

const roleHostOperations = {
  patchProp(element, key, _previous, next) { element.props[key] = next },
  insert(element, parent) { element.parent = parent; parent.children.push(element) },
  remove(element) { if (element.parent) element.parent.children = element.parent.children.filter((child) => child !== element) },
  createElement(type) { return { type, props: {}, children: [], parent: null } },
  createText(text) { return { type: '#text', text: String(text), children: [], parent: null } },
  createComment(text) { return { type: '#comment', text, children: [], parent: null } },
  setText(node, text) { node.text = String(text) },
  setElementText(element, text) { element.text = String(text) },
  parentNode(element) { return element.parent },
  nextSibling() { return null },
  querySelector() { return null },
  setScopeId() {},
  cloneNode(element) { return { ...element } },
  insertStaticContent() { return [] }
}

const roleFormStub = defineComponent({ inheritAttrs: false, setup(_props, context) { context.expose({ validate: async () => true, resetFields() {} }); return () => h('form', context.attrs, context.slots.default?.()) } })
const roleDialogStub = defineComponent({ inheritAttrs: false, setup(_props, context) { return () => h('div', context.attrs, context.slots.default?.()) } })
const roleButtonStub = defineComponent({ inheritAttrs: false, setup(_props, context) { return () => h('button', context.attrs, context.slots.default?.()) } })
const roleTreeStub = defineComponent({ inheritAttrs: false, setup(_props, context) { context.expose({ setChecked() {}, setCheckedNodes() {}, getCheckedKeys: () => [10], getHalfCheckedKeys: () => [], store: { nodesMap: {} } }); return () => h('div', context.attrs) } })
const roleGenericStub = defineComponent({ inheritAttrs: false, setup(_props, context) { return () => h('div', context.attrs, context.slots.default?.()) } })

let roleServer
let roleRenderer
let roleForm
const flushRole = async () => { await new Promise((resolve) => setTimeout(resolve, 0)); await nextTick() }
const mountRoleForm = () => {
  const app = roleRenderer.createApp(roleForm)
  app.component('Dialog', roleDialogStub)
  app.component('ElForm', roleFormStub)
  app.component('ElTree', roleTreeStub)
  app.component('ElButton', roleButtonStub)
  for (const name of ['ElFormItem', 'ElTag', 'ElCard', 'ElSwitch']) app.component(name, roleGenericStub)
  app.directive('loading', {})
  const rootNode = { type: 'root', props: {}, children: [], parent: null }
  return { app, root: rootNode, vm: app.mount(rootNode) }
}

test('用户可见错误说明结果与下一步，不泄露技术表达', () => {
  const networkMessage = getBusinessErrorMessage(new Error('Network Error'), '保存')
  assert.match(networkMessage, /保存失败/)
  assert.doesNotMatch(networkMessage, /数据没有变化/)
  assert.match(networkMessage, /检查网络连接后重试/)
  assert.doesNotMatch(networkMessage, /API|HTTP|状态码|Network Error/i)

  const technicalMessage = getBusinessErrorMessage('HTTP 500 API 调用失败')
  assert.equal(isTechnicalMessage('HTTP 500 API 调用失败'), true)
  assert.doesNotMatch(technicalMessage, /API|HTTP|500|调用失败/i)
  assert.match(getSessionExpiredMessage(), /重新登录/)
})

test('Qwen凭据验证保留后端已脱敏的可操作原因', () => {
  const message = getBusinessErrorMessage(
    'Qwen 对话服务验证失败：API Key 无效，或 API Host 与密钥所属工作空间不匹配',
    '凭据轮换'
  )
  assert.equal(
    message,
    '千问 对话服务验证失败：访问密钥 无效，或 服务地址 与密钥所属工作空间不匹配'
  )
  assert.doesNotMatch(message, /sk-[A-Za-z0-9_-]+/)
})

test('驾驶舱数字与业务状态使用面向用户的格式', () => {
  assert.equal(formatMoney(128500), '12.9万')
  assert.equal(formatPercent(0.253, true), '25.3%')
  assert.equal(formatPercent(42), '42.0%')
  assert.equal(getStatusLabel('in_progress'), '进行中')
  assert.equal(getWarningLabel('high'), '需立即处理')
})

test('首页路由进入经营驾驶舱，不再渲染开源欢迎页', async () => {
  const routeSource = await read('src/router/modules/remaining.ts')
  assert.match(routeSource, /views\/project\/dashboard\/index\.vue/)
  assert.match(routeSource, /title: '经营驾驶舱'/)
  assert.doesNotMatch(routeSource, /views\/Home\/Index\.vue/)
})

test('登录与驾驶舱页面没有用户可见的开发术语或开源宣传', async () => {
  const [loginSource, dashboardSource] = await Promise.all([
    read('src/views/Login/BrandLogin.vue'),
    read('src/views/project/dashboard/index.vue')
  ])
  const visibleSource = `${templateOf(loginSource)}\n${templateOf(dashboardSource)}`
  assert.doesNotMatch(visibleSource, /芋道|iocoder|github|Spring Boot|Vue3|API|HTTP|状态码|数据库字段/i)
  assert.match(visibleSource, /经营驾驶舱/)
  assert.match(visibleSource, /正在更新/)
  assert.match(visibleSource, /当前还没有可统计的项目/)
})

test('驾驶舱具备防重复操作、部分失败说明和空状态下一步', async () => {
  const source = await read('src/views/project/dashboard/index.vue')
  assert.match(source, /:disabled="loading"/)
  assert.match(source, /Promise\.allSettled/)
  assert.match(source, /其他内容已正常展示，现有数据没有被修改/)
  assert.match(source, /empty-action="前往项目台账"/)
})

test('驾驶舱使用统一品牌视觉与中文业务分区', async () => {
  const [dashboardSource, metricSource, panelSource, userInfoSource, appSource] = await Promise.all([
    read('src/views/project/dashboard/index.vue'),
    read('src/views/project/dashboard/components/MetricCard.vue'),
    read('src/views/project/dashboard/components/DashboardPanel.vue'),
    read('src/layout/components/UserInfo/src/UserInfo.vue'),
    read('src/store/modules/app.ts')
  ])
  const visibleSource = templateOf(dashboardSource)
  assert.match(visibleSource, /项目经营中心/)
  assert.match(visibleSource, /项目全局/)
  assert.match(visibleSource, /资金进展/)
  assert.match(dashboardSource, /下一步工作/)
  assert.doesNotMatch(visibleSource, /PROJECT OPERATIONS|PORTFOLIO|CASH FLOW|COST MIX|NEXT ACTION/)
  assert.doesNotMatch(visibleSource, /cockpit__ambient/)
  assert.match(metricSource, /var\(--brand-surface\)/)
  assert.match(panelSource, /var\(--brand-surface\)/)
  assert.match(userInfoSource, /系统管理员/)
  assert.doesNotMatch(userInfoSource, /avatar\.gif/)
  assert.match(appSource, /elColorPrimary: '#176d53'/)
  assert.match(appSource, /leftMenuTextActiveColor: '#f2d79f'/)
})

test('侧栏只保留项目、审批和必要的组织权限入口', () => {
  const menus = [
    {
      path: '/project',
      name: '项目管理',
      children: [
        { path: 'dashboard', component: 'project/dashboard/index', name: '经营驾驶舱' },
        { path: 'base', component: 'project/base/index', name: 'Project base' },
        { path: 'cost-ledger', component: 'project/costLedger/index', name: 'Project cost ledger' },
        { path: 'object-definition', component: 'project/objectDefinition/index', name: 'Project Object Definition' }
      ]
    },
    { path: '/bpm', name: '工作流程', children: [{ path: 'manager/model', name: '流程模型' }] },
    {
      path: '/system',
      name: '系统管理',
      children: [
        { path: 'user', component: 'system/user/index', name: '用户管理' },
        { path: 'role', component: 'system/role/index', name: '角色管理' },
        { path: 'dict', component: 'system/dict/index', name: '字典管理' }
      ]
    },
    { path: '/infra', name: '基础设施' },
    { path: '/pay', name: '支付管理' },
    { path: '/mall', name: '商城系统' }
  ]
  const result = filterBusinessMenus(menus)
  assert.deepEqual(result.map((item) => item.name), ['项目运营', '审批与流程', '组织与权限'])
  assert.deepEqual(result[0].children.map((item) => item.name), ['项目与合同', '费用与报表'])
  assert.deepEqual(result[0].children[0].children.map((item) => item.name), ['项目台账'])
  assert.deepEqual(result[0].children[1].children.map((item) => item.name), ['成本台账'])
  assert.equal(result[0].children[0].children[0].menuPath, '/project/base')
  assert.deepEqual(result[2].children.map((item) => item.name), ['用户管理', '角色管理'])
  assert.equal(result[1].children[0].name, '流程模型')
})

test('生产与外协保留工序任务及其按钮权限', () => {
  const routeMenus = [
    {
      id: 7800,
      path: '/project',
      children: [
        {
          id: 7896,
          parentId: 7800,
          path: 'process-task',
          component: 'project/processTask/index',
          name: '工序任务'
        }
      ]
    }
  ]
  const grouped = filterBusinessMenus(routeMenus)
  const productionGroup = grouped[0].children.find((item) => item.name === '生产与外协')

  assert.ok(productionGroup)
  assert.deepEqual(productionGroup.children.map((item) => item.name), ['工序任务'])
  assert.equal(productionGroup.children[0].component, 'project/processTask/index')
  assert.equal(productionGroup.children[0].path, '/project/process-task')

  const records = [
    { id: 7800, parentId: 0, path: '/project', name: '项目管理', type: 1 },
    {
      id: 7896,
      parentId: 7800,
      path: 'process-task',
      component: 'project/processTask/index',
      name: '工序任务',
      type: 2
    },
    {
      id: 7897,
      parentId: 7896,
      path: 'assign',
      name: '派工',
      permission: 'project:process-task:assign',
      type: 3
    }
  ]

  const filteredRecords = filterBusinessMenuRecords(records)
  assert.deepEqual(filteredRecords.map((record) => record.id), [7800, 7896, 7897])
  assert.equal(filteredRecords[2].permission, 'project:process-task:assign')
})

test('菜单管理与授权树从 1552 条开源菜单中只保留产品业务范围', () => {
  const productMenus = [
    { id: 1, parentId: 0, name: '系统管理', path: '/system', type: 1, status: 0 },
    { id: 2, parentId: 1, name: '用户管理', path: 'user', component: 'system/user/index', type: 2, status: 0 },
    { id: 3, parentId: 2, name: '新增用户', permission: 'system:user:create', type: 3, status: 0 },
    { id: 4, parentId: 1, name: '字典管理', path: 'dict', component: 'system/dict/index', type: 2, status: 0 },
    { id: 5, parentId: 0, name: '工作流程', path: '/bpm', type: 1, status: 0 },
    { id: 6, parentId: 5, name: '流程模型', path: 'model', component: 'bpm/model/index', type: 2, status: 0 },
    { id: 7, parentId: 6, name: '新建流程', permission: 'bpm:model:create', type: 3, status: 0 },
    { id: 8, parentId: 0, name: '项目管理', path: '/project', type: 1, status: 0 },
    { id: 9, parentId: 8, name: '项目台账', path: 'base', component: 'project/base/index', type: 2, status: 0 },
    { id: 10, parentId: 9, name: '新建项目', permission: 'project:base:create', type: 3, status: 0 }
  ]
  const irrelevantMenus = Array.from({ length: 1542 }, (_, index) => ({
    id: 10000 + index,
    parentId: 0,
    name: `开源模块 ${index}`,
    path: `/open-source-${index}`,
    type: 1,
    status: 0
  }))
  const result = filterBusinessMenuRecords([...productMenus, ...irrelevantMenus])

  assert.equal(productMenus.length + irrelevantMenus.length, 1552)
  assert.equal(result.length, 9)
  assert.deepEqual(
    result.filter((menu) => menu.parentId === 0).map((menu) => menu.name),
    ['组织与权限', '审批与流程', '项目运营']
  )
  assert.deepEqual(result.filter((menu) => menu.type === 3).map((menu) => menu.name), [
    '新增用户',
    '新建流程',
    '新建项目'
  ])
  assert.equal(result.some((menu) => menu.name === '字典管理'), false)

  const searchResult = filterBusinessMenuRecordsByQuery(result, { name: '新建项目' })
  assert.deepEqual(searchResult.map((menu) => menu.name), ['项目运营', '项目台账', '新建项目'])
})

test('角色和租户套餐保存时保留页面未展示的历史授权', async () => {
  assert.deepEqual(mergeManagedMenuIds([1, 2, 9000], [1, 2, 3], [1, 3]), [9000, 1, 3])

  const menus = [
    { id: 1, parentId: 0, path: '/system', name: '系统管理' },
    { id: 2, parentId: 1, path: 'tenant', name: '租户管理' },
    { id: 3, parentId: 2, component: 'system/tenant/index', name: '租户列表' },
    { id: 4, parentId: 3, name: '新增租户' },
    { id: 5, parentId: 1, path: 'user', component: 'system/user/index', name: '用户管理' },
    { id: 6, parentId: 0, path: '/bpm', name: '原分组' },
    { id: 7, parentId: 6, path: 'manager', name: '流程管理' }
  ]
  const roleMenus = filterBusinessMenuRecords(menus, { roleAssignment: true })
  assert.deepEqual(roleMenus.map(({ id, name }) => [id, name]), [
    [1, '组织与权限'], [5, '用户管理'], [6, '工作流程'], [7, '流程管理']
  ])
  const manageableIds = roleMenus.map(({ id }) => id)
  assert.deepEqual(mergeManagedMenuIds([1, 2, 3], manageableIds, [5, 4]), [2, 3, 5])
  assert.equal(filterBusinessMenuRecords(menus).some(({ id }) => id === 4), true)

  const [roleSource, tenantPackageSource, menuSource] = await Promise.all([
    read('src/views/system/role/RoleAssignMenuForm.vue'),
    read('src/views/system/tenantPackage/TenantPackageForm.vue'),
    read('src/views/system/menu/index.vue')
  ])
  assert.match(roleSource, /formData\.value\.id = row\.id/)
  assert.match(roleSource, /mergeManagedMenuIds\(originalMenuIds\.value/)
  assert.match(tenantPackageSource, /mergeManagedMenuIds\(/)
  assert.match(menuSource, /filterBusinessMenuRecordsByQuery/)
  assert.doesNotMatch(templateOf(menuSource), /功能权限|菜单路由|权限标识|组件路径|组件名称/)
})

test('角色菜单表单以真实组件行为提交有效 roleId 且保持 payload', async () => {
  const assignments = []
  globalThis.__pcRoleMessages = { successes: [], success(message) { this.successes.push(message) } }
  globalThis.__pcRoleApi = {
    menus: async () => [{ id: 10, parentId: 0 }],
    roleMenus: async () => [10, 9000],
    merge: (original, manageable, selected) => [...new Set([...original, ...selected])],
    assign: async (data) => { assignments.push(data); return true }
  }
  roleServer = await createServer({ appType: 'custom', configFile: false, mode: 'test', plugins: [roleFormPlugin], server: { middlewareMode: true }, optimizeDeps: { noDiscovery: true } })
  roleForm = (await roleServer.ssrLoadModule(roleFormId)).default
  roleRenderer = createRenderer(roleHostOperations)
  const mounted = mountRoleForm()
  await mounted.vm.$.exposed.open({ id: 42, name: '角色', code: 'role' })
  await flushRole()
  await mounted.vm.$.setupState.submitForm()

  assert.deepEqual(assignments, [{ roleId: 42, menuIds: [10, 9000] }])
  assert.deepEqual(globalThis.__pcRoleMessages.successes, ['common.updateSuccess'])
  await roleServer.close()
})

test('角色菜单表单在 roleId 尚未建立时显式报错且不调用授权 API', async () => {
  let assignCalls = 0
  const errors = []
  globalThis.__pcRoleMessages = {
    successes: [],
    success(message) { this.successes.push(message) },
    error(message) { errors.push(message) }
  }
  globalThis.__pcRoleApi.assign = async () => { assignCalls += 1 }
  const mounted = mountRoleForm()
  await mounted.vm.$.setupState.submitForm()

  assert.equal(assignCalls, 0)
  assert.deepEqual(errors, ['角色信息尚未加载完成'])
  await roleServer.close()
})

test('项目台账提供有权限的新建入口和面向用户的新增反馈', async () => {
  const [pageSource, apiSource] = await Promise.all([
    read('src/views/project/base/index.vue'),
    read('src/api/project/base/index.ts')
  ])
  const visibleSource = templateOf(pageSource)
  assert.match(visibleSource, /新建项目/)
  assert.match(visibleSource, /project:base:create/)
  assert.match(pageSource, /:disabled="createSaving"/)
  assert.match(pageSource, /:max="MAX_PRODUCT_QUANTITY"/)
  assert.match(pageSource, /产品数量不能超过 99,999,999,999,999/)
  assert.match(pageSource, /已填写内容仍保留/)
  assert.match(apiSource, /\/project\/base\/create/)
  assert.match(apiSource, /suppressBusinessError: true/)
  assert.doesNotMatch(visibleSource, /负责人用户 ID|所属部门 ID|归集合同 ID|label="ID"/)
})
