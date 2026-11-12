import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import test from 'node:test'

const root = join(import.meta.dirname, '..')
const read = (path) => {
  const absolute = join(root, path)
  assert.equal(existsSync(absolute), true, `缺少PH2-059文件：${path}`)
  return readFileSync(absolute, 'utf8')
}

test('注册登录、工作台、功能、个人与合同页面', () => {
  const pages = JSON.parse(read('src/pages.json')).pages.map((item) => item.path)
  for (const path of [
    'pages/login/index',
    'pages/home/index',
    'pages/features/index',
    'pages/profile/index',
    'pages/contracts/index',
    'pages/contracts/detail'
  ]) assert.ok(pages.includes(path), `pages.json未注册：${path}`)
})

test('鉴权沿用租户166并同步权限快照', () => {
  const authApi = read('src/api/auth.ts')
  const authStore = read('src/stores/auth.ts')
  assert.match(authApi, /SINGLE_TENANT_ID\s*=\s*'166'/)
  assert.match(authApi, /\/system\/auth\/login/)
  assert.match(authApi, /\/system\/auth\/get-permission-info/)
  assert.match(authStore, /savePermissions/)
  assert.match(authStore, /clearSession/)
  assert.doesNotMatch(`${authApi}\n${authStore}`, /\bwindow\b|\blocalStorage\b/)
})

test('工作台四项指标均使用真实接口且分别保存失败状态', () => {
  const api = read('src/api/workbench.ts')
  const page = read('src/pages/home/index.vue')
  for (const endpoint of [
    '/project/mobile/process-task/page',
    '/project/mobile/work-report/page',
    '/project/approval/task/todo-page',
    '/project/mobile/process-handover/page'
  ]) assert.ok(api.includes(endpoint), `缺少工作台接口：${endpoint}`)
  assert.match(page, /status:\s*'loading'/)
  assert.match(page, /status:\s*'error'/)
  assert.doesNotMatch(page, /catch\s*\([^)]*\)\s*\{\s*[^}]*total:\s*0/)
})

test('功能入口同时校验菜单组件与权限', () => {
  const catalog = read('src/domain/businessMenuCatalog.ts')
  assert.match(catalog, /collectMenuComponents/)
  assert.match(catalog, /availableBusinessEntries/)
  assert.match(catalog, /components\.has\(entry\.component\)/)
  assert.match(catalog, /grants\.has\(entry\.permission\)/)
})

test('工作台、功能入口与底部导航使用可识别图标而不是单字占位符', () => {
  const icon = read('src/components/AppIcon.vue')
  const home = read('src/pages/home/index.vue')
  const features = read('src/pages/features/index.vue')
  const nav = read('src/components/BottomNav.vue')
  const catalog = read('src/domain/businessMenuCatalog.ts')

  assert.match(icon, /\/static\/icons\/\$\{props\.name\}\.png/)
  assert.match(home, /<AppIcon name="task"/)
  assert.match(home, /<AppIcon :name="entry\.icon"/)
  assert.match(features, /<AppIcon :name="entry\.icon"/)
  assert.match(nav, /icon:\s*'home'/)
  assert.doesNotMatch(`${home}\n${features}\n${nav}`, />[序报审交营项合费领验首功我]</)
  assert.doesNotMatch(catalog, /\bsymbol\s*:/)
})

test('工作台与全部功能只展示已迁移且可进入的业务入口', () => {
  const home = read('src/pages/home/index.vue')
  const features = read('src/pages/features/index.vue')
  const catalog = read('src/domain/businessMenuCatalog.ts')

  assert.match(catalog, /availableRoutedBusinessEntries/)
  assert.match(home, /availableRoutedBusinessEntries/)
  assert.match(features, /availableRoutedBusinessEntries/)
  assert.doesNotMatch(`${home}\n${features}`, /正在升级|升级中/)
})

test('H5与小程序共用手机画布且不扩展为宽屏页面', () => {
  const home = read('src/pages/home/index.vue')
  const features = read('src/pages/features/index.vue')
  const nav = read('src/components/BottomNav.vue')
  const theme = read('src/styles/theme.scss')


  assert.match(home, /class="zx-page-shell"/)
  assert.match(features, /class="zx-page-shell"/)
  assert.match(theme, /\.zx-page-shell[\s\S]*max-width:\s*520px/)
  assert.match(nav, /max-width:\s*520px/)
  assert.doesNotMatch(home, /@media\s*\(min-width:\s*768px\)/)
  assert.doesNotMatch(features, /@media\s*\(min-width:\s*768px\)/)
  assert.match(features, /feature-card__arrow/)
  assert.doesNotMatch(`${home}\n${features}`, />TODAY<|>OPERATIONS<|>AUTHORIZED TOOLS</)
})

test('底部导航与页面内容左右对齐且按钮不显示默认边框', () => {
  const nav = read('src/components/BottomNav.vue')
  assert.match(nav, /width:\s*calc\(100%\s*-\s*56rpx\)/)
  assert.match(nav, /max-width:\s*520px/)
  assert.match(nav, /\.bottom-nav__item\s*\{[^}]*border:\s*0/)
  assert.match(nav, /\.bottom-nav__item::after\s*\{[^}]*border:\s*0/)
})

test('合同个人中心等二级页面与固定弹层统一使用手机画布', () => {
  const theme = read('src/styles/theme.scss')
  const business = read('src/styles/business-pages.scss')
  const contracts = read('src/pages/contracts/index.vue')

  assert.match(business, /\.business-page\{[^}]*max-width:520px/)
  for (const rootClass of ['contracts-page', 'detail-page', 'profile-page', 'foundation-page', 'login-page']) {
    assert.match(theme, new RegExp(`\\.${rootClass}[\\s\\S]*max-width:\\s*520px`), `二级页面未统一手机画布：${rootClass}`)
  }
  assert.match(theme, /\.form-sheet[\s\S]*max-width:\s*520px/)
  assert.match(theme, /\.foundation-page\s+\.bottom-bar[\s\S]*max-width:\s*520px/)
  assert.match(contracts, /class="form-sheet"/)
})

test('首页经营驾驶舱摘要按权限加载真实数据并独立处理失败', () => {
  const dashboard = read('src/components/HomeDashboard.vue')
  const api = read('src/api/dashboard.ts')
  const home = read('src/pages/home/index.vue')
  const theme = read('src/styles/theme.scss')

  assert.match(api, /\/project\/dashboard\/summary/)
  assert.match(api, /businessNode:\s*'经营驾驶舱摘要'/)
  assert.match(home, /const canViewDashboard\s*=\s*computed\(\(\)\s*=>\s*authState\.permissions\.includes/)
  assert.match(home, /authState\.permissions\.includes\('project:dashboard:query'\)/)
  assert.match(home, /getDashboardSummary/)
  assert.match(home, /:status="dashboardState.status"/)
  assert.match(dashboard, /status\s*===\s*'error'/)
  assert.match(dashboard, /重新加载/)
  assert.match(dashboard, /平均验收进度/)
  assert.match(theme, /prefers-reduced-motion:\s*reduce/)
  assert.doesNotMatch(home, /catch\s*\([^)]*\)\s*\{\s*[^}]*totalCostAmount:\s*0/)
})

test('合同保留列表详情及全部既有动作', () => {
  const api = read('src/api/contracts.ts')
  for (const endpoint of [
    '/project/mobile/contract/page',
    '/project/mobile/contract/get',
    '/project/mobile/contract/create',
    '/project/mobile/contract/update',
    '/project/mobile/contract/void',
    '/project/mobile/contract/bind',
    '/project/mobile/contract/unbind',
    '/project/mobile/contract/transfer'
  ]) assert.ok(api.includes(endpoint), `缺少合同接口：${endpoint}`)
  assert.match(api, /updateContract[\s\S]*query:\s*\{\s*id\s*\}/)
  assert.match(api, /voidContract[\s\S]*query:\s*\{\s*id\s*\}/)
  assert.match(read('src/pages/contracts/index.vue'), /attachmentUrls/)
  assert.match(read('src/pages/contracts/detail.vue'), /changeReason/)
})

