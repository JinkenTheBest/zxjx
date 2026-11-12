// PH2-079：真实调度记录只读回归，凭据仅从环境变量读取。
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { mkdirSync } from 'node:fs'
const require = createRequire(import.meta.url)
const { chromium, request } = require(process.env.PLAYWRIGHT_MODULE || 'playwright')
const api = await request.newContext({ baseURL: 'http://127.0.0.1:48080/admin-api/', extraHTTPHeaders: { 'tenant-id': '166' } })
let browser
try {
  const login = await (await api.post('system/auth/login', { data: { username: process.env.ZXJX_UI_USERNAME, password: process.env.ZXJX_UI_PASSWORD } })).json()
  assert.equal(login.code, 0, '只读调度页面验证登录失败')
  const token = login.data.accessToken
  const info = await (await api.get('system/auth/get-permission-info', { headers: { Authorization: `Bearer ${token}` } })).json()
  assert.equal(info.code, 0, '调度页面权限读取失败')
  browser = await chromium.launch({ headless: true, executablePath: process.env.PLAYWRIGHT_CHROMIUM })
  const context = await browser.newContext({ viewport: { width: 390, height: 844 } })
  await context.addInitScript(({ token, permissions }) => {
    if (location.origin !== 'http://127.0.0.1:5175') return
    localStorage.setItem('zxjx-mobile-access-token', token)
    localStorage.setItem('zxjx-mobile-tenant-id', '166')
    localStorage.setItem('zxjx-mobile-permissions', JSON.stringify(permissions))
  }, { token, permissions: info.data.permissions })
  const page = await context.newPage(), errors = [], writes = []
  page.on('pageerror', error => errors.push(error.message))
  await page.route('**/admin-api/**', async route => {
    if (!['GET', 'OPTIONS'].includes(route.request().method())) { writes.push(route.request().method()); await route.abort(); return }
    await route.continue()
  })
  mkdirSync('../docs/verification/ph2-079', { recursive: true })
  for (const width of [390, 1440]) {
    await page.setViewportSize({ width, height: 844 })
    await page.goto('about:blank')
    await page.goto('http://127.0.0.1:5175/#/pages/features/index', { waitUntil: 'networkidle' })
    await page.locator('.feature-card').filter({ hasText: '调度记录' }).click()
    await page.locator('.record-list .business-card').first().waitFor()
    const filterBefore = await page.locator('.filters').innerText()
    const firstTitle = await page.locator('.business-card__title').first().innerText()
    await page.locator('.business-actions uni-button').first().click()
    await page.getByText('调度记录详情', { exact: true }).waitFor()
    assert.equal(await page.getByText('返回调度记录', { exact: true }).count(), 0, '详情仍有大块返回按钮')
    const back = page.locator('.page-header__back')
    assert.equal(await back.count(), 1, '详情必须保留一个页头返回箭头')
    const arrowBounds = await back.boundingBox(), titleBounds = await page.locator('.page-header__title').boundingBox()
    assert.ok(arrowBounds.x < titleBounds.x, '箭头应在标题左侧')
    assert.equal(await page.locator('.detail-row').count(), 7, '详情七项信息必须保留')
    assert.equal(await page.locator('.business-card__title').innerText(), firstTitle)
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), false)
    await page.screenshot({ path: `../docs/verification/ph2-079/dispatch-back-${width}.png`, fullPage: true })
    await back.click()
    await page.getByText('调度记录', { exact: true }).waitFor()
    assert.equal(await page.locator('.filters').innerText(), filterBefore, '详情返回不应清空筛选')
    assert.equal(await page.locator('.business-card__title').first().innerText(), firstTitle)
    await page.locator('.page-header__back').click()
    await page.waitForURL('**/#/pages/features/index')
  }
  assert.deepEqual(errors, [])
  assert.deepEqual(writes, [])
  console.log('PH2-079 调度详情390/1440：页头箭头、移除大按钮、七项字段、返回保留列表和筛选、列表返回功能页通过；业务写请求0。')
} finally { await browser?.close(); await api.dispose() }
