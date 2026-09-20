import assert from 'node:assert/strict'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { after, before, test } from 'node:test'
import { createServer } from 'vite'
import { createMemoryHistory, createRouter } from 'vue-router'

const appRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
let server
let filterBusinessMenus
let generateRoute

const projectMenu = (children) => [
  {
    id: 7800,
    parentId: 0,
    path: '/project',
    name: '项目运营',
    type: 1,
    visible: true,
    alwaysShow: true,
    children
  }
]

const menu = ({ id, path, name, component, componentName }) => ({
  id,
  parentId: 7800,
  path,
  name,
  component,
  componentName,
  type: 2,
  visible: true,
  alwaysShow: true,
  keepAlive: true
})

before(async () => {
  server = await createServer({
    root: appRoot,
    appType: 'custom',
    mode: 'test',
    server: { middlewareMode: true },
    optimizeDeps: { noDiscovery: true }
  })
  const businessMenu = await server.ssrLoadModule('/src/store/modules/businessMenu.mjs')
  const routerHelper = await server.ssrLoadModule('/src/utils/routerHelper.ts')
  filterBusinessMenus = businessMenu.filterBusinessMenus
  generateRoute = routerHelper.generateRoute
})

after(async () => {
  await server?.close()
})

test('permission menu with the real contract componentName resolves the contract page', () => {
  const menus = projectMenu([
    menu({
      id: 7929,
      path: 'contract',
      name: '合同',
      component: 'project/contract/index',
      componentName: 'ProjectContract'
    })
  ])
  const filteredMenus = filterBusinessMenus(menus)
  const contractMenu = filteredMenus[0].children
    .flatMap((group) => group.children || [])
    .find((route) => route.component === 'project/contract/index')

  assert.ok(contractMenu)
  assert.equal(contractMenu.path, '/project/contract')
  assert.equal(contractMenu.componentName, 'ProjectContract')

  const router = createRouter({
    history: createMemoryHistory(),
    routes: generateRoute(filteredMenus)
  })
  const resolved = router.resolve('/project/contract')

  assert.equal(resolved.matched.some((route) => route.path === '/project/contract'), true)
  assert.equal(resolved.matched.some((route) => route.name === '404Page'), false)
})

test('a project menu without a contract leaf does not create a contract route', () => {
  const filteredMenus = filterBusinessMenus(projectMenu([
    menu({ id: 7801, path: 'base', name: '项目台账', component: 'project/base/index', componentName: 'ProjectBase' })
  ]))
  const router = createRouter({
    history: createMemoryHistory(),
    routes: generateRoute(filteredMenus)
  })

  assert.equal(router.resolve('/project/contract').matched.length, 0)
  assert.notEqual(router.resolve('/project/base').matched.length, 0)
})

test('other project pages keep their own group and leaf route identity', () => {
  const filteredMenus = filterBusinessMenus(projectMenu([
    menu({ id: 7801, path: 'base', name: '项目台账', component: 'project/base/index', componentName: 'ProjectBase' }),
    menu({ id: 7930, path: 'plan-approval', name: '计划审批', component: 'project/planApproval/index', componentName: 'ProjectPlanApproval' })
  ]))
  const routes = generateRoute(filteredMenus)
  const router = createRouter({ history: createMemoryHistory(), routes })

  assert.notEqual(router.resolve('/project/base').matched.length, 0)
  assert.notEqual(router.resolve('/project/plan-approval').matched.length, 0)
  assert.equal(routes[0].children?.some((route) => route.name === 'ProjectContractGroup'), true)
})
