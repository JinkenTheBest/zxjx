// PH2-018：连接当前开发服务，登录后仅允许业务GET，不保存工费。
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { mkdirSync } from 'node:fs'
const require = createRequire(import.meta.url)
const { chromium, request } = require(process.env.PLAYWRIGHT_MODULE || 'playwright')
const api = await request.newContext({ baseURL: 'http://127.0.0.1:48080/admin-api/', extraHTTPHeaders: { 'tenant-id': '166' } })
let browser, page
try {
  const login = await (await api.post('system/auth/login', { data: { username: process.env.ZXJX_UI_USERNAME, password: process.env.ZXJX_UI_PASSWORD } })).json()
  assert.equal(login.code, 0, '工费页面验证登录失败')
  const token = login.data.accessToken
  const info = await (await api.get('system/auth/get-permission-info', { headers: { Authorization: `Bearer ${token}` } })).json()
  assert.equal(info.code, 0, '工费页面权限读取失败')
  const tasks = await (await api.get('project/process-task/page?pageNo=1&pageSize=10', { headers: { Authorization: `Bearer ${token}` } })).json()
  assert.equal(tasks.code, 0, '实际工序列表读取失败')
  assert.ok(tasks.data.list.length > 0, '真实工序数据为空，不能据此声明有数据页面已验')
  for (const task of tasks.data.list) {
    assert.ok(Object.hasOwn(task, 'additionalLaborAmount'), '当前后端缺少累计追加响应字段')
    assert.ok(Object.hasOwn(task, 'totalLaborAmount'), '当前后端缺少总工费响应字段')
  }
  browser = await chromium.launch({ headless: true, executablePath: process.env.PLAYWRIGHT_CHROMIUM })
  const context = await browser.newContext({ viewport: { width: 390, height: 844 } })
  await context.addInitScript(({ token, permissions }) => {
    if (location.origin !== 'http://127.0.0.1:5175') return
    localStorage.setItem('zxjx-mobile-access-token', token)
    localStorage.setItem('zxjx-mobile-tenant-id', '166')
    localStorage.setItem('zxjx-mobile-permissions', JSON.stringify(permissions))
  }, { token, permissions: info.data.permissions })
  page = await context.newPage()
  const errors = [], writes = []
  page.on('pageerror', error => errors.push(error.message))
  await page.route('**/admin-api/**', async route => {
    if (!['GET', 'OPTIONS'].includes(route.request().method())) { writes.push(route.request().method()); await route.abort(); return }
    await route.continue()
  })
  let formFixture = false
  await page.route('**/project/process-task/page*', async route => {
    if (!formFixture) { await route.continue(); return }
    await route.fulfill({ json: { ...tasks, data: { ...tasks.data, total: 1, list: [{ ...tasks.data.list[0], projectType: 'PROCESS', status: 'paused', startTime: '2026-10-01 08:00:00' }] } } })
  })
  mkdirSync('../docs/verification/ph2-018', { recursive: true })
  for (const width of [390, 1440]) {
    await page.setViewportSize({ width, height: 844 })
    await page.goto('http://127.0.0.1:5175/#/pages/process-tasks/index', { waitUntil: 'networkidle' })
    await page.locator('.record-list .business-card').first().waitFor()
    assert.ok((await page.locator('.record-list').innerText()).includes('累计追加工费'))
    assert.ok((await page.locator('.record-list').innerText()).includes('工序总工费'))
    await page.screenshot({ path: `../docs/verification/ph2-018/real-list-${width}.png`, fullPage: true })
    formFixture = true
    await page.reload({ waitUntil: 'networkidle' })
    const card = page.locator('.record-list .business-card').filter({ has: page.locator('uni-button').filter({ hasText: /^派工$/ }) }).first()
    await card.locator('uni-button').filter({ hasText: /^派工$/ }).click()
    await page.getByText('本次追加工费（元，选填）', { exact: true }).waitFor()
    const amount = page.locator('.form-field').filter({ hasText: '本次追加工费' }).locator('input')
    await amount.fill('1.001')
    await page.locator('uni-button.primary-submit').click()
    assert.match(await page.locator('.form-error').innerText(), /金额/)
    assert.equal(await amount.inputValue(), '1.001', '错误时应保留输入')
    await amount.fill('0')
    assert.equal(await page.getByText('工费日期 *', { exact: true }).count(), 1, '0金额也必须显示日期')
    assert.match(await page.locator('.section-note').innerText(), /未开始|操作当月/)
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), false)
    await page.screenshot({ path: `../docs/verification/ph2-018/assignment-${width}.png`, fullPage: true })
    await page.locator('.page-header__back').click()
    await page.locator('.record-list').waitFor()
    formFixture = false
    await page.goto('http://127.0.0.1:5175/#/pages/dispatch-history/index', { waitUntil: 'networkidle' })
    await page.locator('.record-list .business-card').first().waitFor()
    await page.locator('.business-actions uni-button').first().click()
    await page.getByText('调度记录详情', { exact: true }).waitFor()
    const detailText = await page.locator('.detail-list').innerText()
    assert.match(detailText, /本次追加工费/)
    assert.match(detailText, /工费日期/)
    assert.equal(await page.locator('.page-header__back').count(), 1)
    await page.screenshot({ path: `../docs/verification/ph2-018/history-${width}.png`, fullPage: true })
    await page.goto('about:blank')
  }
  assert.deepEqual(errors, [])
  assert.deepEqual(writes, [])
  console.log('PH2-018当前48080/5175真实列表/历史详情读取通过；390/1440追加表单用隔离响应paused样本验证，非法金额保留与0日期显示通过；业务写请求0。实际新增事实与回滚/并发另由隔离MySQL测试，真实可操作任务不足不冒充实际表单写入验收。')
} catch (error) {
  if (page) {
    console.log('页面诊断', JSON.stringify({ url: page.url(), actions: await page.locator('.business-actions').allTextContents(), filters: await page.locator('.filters').allTextContents() }))
    await page.screenshot({ path: '../docs/verification/ph2-018/ui-diagnostic.png', fullPage: true })
  }
  throw error
} finally { await browser?.close(); await api.dispose() }
