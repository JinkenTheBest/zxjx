// PH2-071：仅在宿主连接已运行的 5175；所有后台响应均为隔离夹具。
// 不登录、不读取真实 token、不启动服务、不向真实后台转发请求。
// 复用已核对的 PH2-041 同接口夹具；本脚本不验证真实授权、入账或微信小程序。
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { mkdirSync, writeFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { permissions, authInfo, record, monthly, tailMonthly, companyMonthly, history } from '../../docs/verification/ph2-041/qa-ui-fixtures.mjs'

const require = createRequire(import.meta.url)
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || 'C:/Users/11242/AppData/Local/npm-cache/_npx/e41f203b7505f1fb/node_modules/playwright')
const target = 'http://127.0.0.1:5175'
const backend = 'http://127.0.0.1:48080'
const base = '/project/monthly-expense'
const output = new URL('../../.planning/ph2-071-20261021/', import.meta.url)
const reportName = process.env.ZXJX_UI_REPORT_NAME || 'mobile-browser'
const scenarioFilter = process.env.ZXJX_UI_SCENARIO || ''
assert.match(reportName, /^[A-Za-z0-9_-]+$/, '证据名称只能包含英文、数字、下划线和连字符')
mkdirSync(output, { recursive: true })
const results = [], logs = []
const action = (scope, name) => scope.locator(`[data-action="${name}"]`)
const field = (scope, name) => scope.locator(`[data-field="${name}"]`)
const snapshot = (scope, name) => scope.locator(`[data-snapshot="${name}"]`)
const isBackend = address => {
  const url = new URL(address)
  return url.port === '48080' || /\/admin-api(?:\/|$)/.test(url.pathname)
}
const success = data => ({ code: 0, data, msg: '' })
const failure = () => ({ code: 9941071, data: null, msg: '月度费用操作失败：PH2-071 隔离故障，请重试' })
const log = message => { logs.push(message); console.log(message) }
const assertMoney = async (locator, expected) => {
  await locator.waitFor()
  const text = (await locator.innerText()).replaceAll(',', '').replaceAll('，', '')
  assert.deepEqual(text.match(/[+-]?\d+(?:\.\d+)?/g), [expected], `金额或正负号未原样显示：期望 ${expected}，实际 ${text}`)
}
const amountInput = page => page.locator('input[data-field="totalAmount"], [data-field="totalAmount"] input')
const initialMonthly = () => monthly({ version: '1', confirmedTotalAmount: '1500.00', projectAmount: '1500.00', allocatedTotal: '1500.00', allocations: monthly().allocations.map((row, index) => ({ ...row, unroundedAmount: index ? '375.00' : '1125.00', roundedAmount: index ? '375.00' : '1125.00', amount: index ? '375.00' : '1125.00' })) })
let browser

async function run(name, scenario, allowed = permissions, deviceScaleFactor = 1, hasTouch = false) {
  if (scenarioFilter && scenarioFilter !== name) return
  const context = await browser.newContext({ viewport: { width: 390, height: 844 }, deviceScaleFactor, hasTouch, isMobile: hasTouch, serviceWorkers: 'block' })
  context.setDefaultTimeout(12000)
  context.setDefaultNavigationTimeout(25000)
  const page = await context.newPage()
  const state = {
    rows: [record({ totalAmount: '1000.00', monthlyTotalAmount: '1500.00', allocationVersion: '1' }), record({ id: '9941041002', totalAmount: '500.00', monthlyTotalAmount: '1500.00', allocationVersion: '1' }), record({ id: '9941041003', totalAmount: '200.00', status: 'pending', confirmUserName: '', confirmTime: '' })],
    monthly: initialMonthly(), history: history(), allowed,
    pageFailure: false, getFailure: false, historyFailure: false, writeResult: 'error', onSuccess: () => {}
  }
  const requests = [], writes = [], unexpected = [], pageErrors = [], consoleErrors = [], sources = [], evidenceErrors = [], layout = [], touch = []
  const backendEvents = [], intercepted = new Set(), visited = new Set()
  context.on('request', request => { if (isBackend(request.url())) backendEvents.push(request) })
  page.on('pageerror', error => pageErrors.push(error.message))
  page.on('console', message => { if (message.type() === 'error') consoleErrors.push(message.text()) })
  page.on('response', response => {
    const url = new URL(response.url())
    if (url.origin === target && /\/src\/(pages\/monthly-expense\/|components\/BusinessMonthPicker)/.test(url.pathname)) sources.push({ path: url.pathname + url.search, status: response.status() })
  })
  await context.addInitScript(({ target, allowed }) => {
    if (location.origin !== target) return
    localStorage.setItem('zxjx-mobile-access-token', 'PH2-071-ISOLATED-NOT-A-REAL-TOKEN')
    localStorage.setItem('zxjx-mobile-tenant-id', '166')
    localStorage.setItem('zxjx-mobile-permissions', JSON.stringify(allowed))
  }, { target, allowed })
  // 一条全域拦截器同时覆盖任意主机的 admin-api 以及 48080 的非标准路径。
  await context.route('**/*', async route => {
    const request = route.request(), url = new URL(request.url()), method = request.method()
    if (!isBackend(request.url())) { await route.continue(); return }
    intercepted.add(request)
    const endpoint = url.pathname.replace(/^.*?\/admin-api(?=\/|$)/, '')
    requests.push({ method, origin: url.origin, endpoint, query: Object.fromEntries(url.searchParams) })
    const headers = { 'Access-Control-Allow-Origin': target, 'Access-Control-Allow-Headers': request.headers()['access-control-request-headers'] || 'authorization,content-type,tenant-id', 'Access-Control-Allow-Methods': 'GET,POST,PUT,OPTIONS', 'Access-Control-Allow-Credentials': 'true' }
    const fulfill = json => route.fulfill({ json, headers })
    if (url.origin !== backend || !url.pathname.startsWith('/admin-api/')) {
      unexpected.push({ method, endpoint, reason: '后台地址不符合当前 48080 直连约定，已阻断' })
      await route.abort('blockedbyclient'); return
    }
    if (method === 'OPTIONS') { await route.fulfill({ status: 204, headers }); return }
    if (method !== 'GET') {
      if (!(method === 'POST' && [base + '/create', base + '/confirm'].includes(endpoint) || method === 'PUT' && endpoint === base + '/update')) {
        unexpected.push({ method, endpoint, reason: '未预期写入已阻断' }); await fulfill(failure()); return
      }
      const payload = request.postDataJSON()
      writes.push({ method, endpoint, payload })
      if (state.writeResult === 'success') state.onSuccess(endpoint, payload)
      await fulfill(state.writeResult === 'error' ? failure() : success(state.writeResult === 'false' ? false : endpoint.endsWith('/create') ? '9941041999' : true)); return
    }
    let data
    if (endpoint === '/system/auth/get-permission-info') data = authInfo(state.allowed)
    else if (endpoint === '/system/dict-data/simple-list') data = []
    else if (endpoint === base + '/page') {
      if (state.pageFailure) { await fulfill(failure()); return }
      const month = url.searchParams.get('expenseMonth'), type = url.searchParams.get('expenseType')
      const rows = state.rows.filter(row => (!month || row.expenseMonth === month) && (!type || row.expenseType === type))
      data = { list: rows, total: rows.length }
    } else if (endpoint === base + '/get') {
      if (state.getFailure) { await fulfill(failure()); return }
      const row = state.rows.find(item => item.id === url.searchParams.get('id'))
      if (!row) { unexpected.push({ method, endpoint, reason: '读取了夹具不存在的记录' }); await fulfill(failure()); return }
      data = { record: row, monthly: state.monthly }
    } else if (endpoint === base + '/history-page') {
      if (state.historyFailure) { await fulfill(failure()); return }
      data = { list: state.history, total: state.history.length }
    } else {
      unexpected.push({ method, endpoint, reason: '未预期读取已阻断' }); await fulfill(failure()); return
    }
    await fulfill(success(data))
  })
  assert.equal(typeof context.routeWebSocket, 'function', '现有 Playwright 缺少 WebSocket 隔离能力；停止，不转发后台')
  await context.routeWebSocket(url => isBackend(url.toString()), socket => {
    unexpected.push({ method: 'WEBSOCKET', endpoint: socket.url(), reason: '后台 WebSocket 已阻断' }); socket.close()
  })
  const counts = () => {
    const forwarded = backendEvents.filter(request => !intercepted.has(request))
    return { observedBackendRequests: backendEvents.length, isolatedBackendRequests: intercepted.size, realBackendReads: forwarded.filter(request => request.method() === 'GET').length, realBackendWrites: forwarded.filter(request => !['GET', 'HEAD', 'OPTIONS'].includes(request.method())).length, realBackendRequests: forwarded.length, fixtureBusinessWrites: writes.length }
  }
  const settle = async () => {
    await page.waitForLoadState('networkidle')
    await page.locator('.business-state--loading').waitFor({ state: 'hidden' })
  }
  const goto = async route => {
    visited.add(route.split('?')[0])
    await page.goto('about:blank')
    await page.goto(`${target}/#/pages/monthly-expense/${route}`, { waitUntil: 'domcontentloaded' })
    await page.locator('.secondary-page').waitFor(); await settle()
  }
  const shot = async (suffix, fullPage = true) => {
    await settle()
    if (fullPage) await page.screenshot({ path: fileURLToPath(new URL(`${reportName}-${name}-${suffix}.png`, output)), fullPage: true, animations: 'disabled' })
    await page.screenshot({ path: fileURLToPath(new URL(`${reportName}-${name}-${suffix}-viewport.png`, output)), fullPage: false, animations: 'disabled' })
  }
  const noOverflow = async () => assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), false, '月度费用页面横向溢出')
  const responseTo = endpoint => page.waitForResponse(response => new URL(response.url()).pathname === '/admin-api' + base + endpoint)
  const submitFailure = async endpoint => {
    const before = writes.length
    await Promise.all([responseTo(endpoint), action(page, 'save').click()])
    await page.locator('.form-error').waitFor(); await settle()
    assert.equal(writes.length, before + 1, '一次点击必须且只能提交一次隔离写请求')
    const message = (await page.locator('.form-error').innerText()).trim()
    assert.match(message, /^月度费用(?:操作|录入|修改|确认)(?:失败)?[：:]/, `失败未明确业务节点：${message}`)
    assert.match(message, /失败[：:]\s*\S+/, `失败未明确原因：${message}`)
    assert.doesNotMatch(message, /已成功|操作成功|确认成功/, '失败提示包含成功信息')
  }
  let timer, result
  try {
    await Promise.race([
      scenario({ page, state, requests, writes, goto, settle, shot, noOverflow, responseTo, submitFailure, layout, touch }),
      new Promise((_, reject) => { timer = setTimeout(() => reject(new Error(`场景 ${name} 超过 120 秒预算`)), 120000) })
    ])
    const network = counts()
    assert.equal(network.realBackendRequests, 0, '出现未隔离的真实后台请求')
    assert.deepEqual(unexpected, [], '出现未预期请求，已隔离阻断')
    assert.deepEqual(pageErrors, [], '页面产生运行异常')
    assert.deepEqual(consoleErrors, [], '页面产生控制台错误')
    for (const route of visited) assert.ok(sources.some(source => source.path.includes(`/pages/monthly-expense/${route}.vue`) && source.status === 200), `未取得当前 Vite 的 ${route}.vue 组件请求`)
    result = { name, status: 'passed' }
    log(`${name}：通过；真实后台读写 0，隔离写 ${writes.length}。`)
  } catch (error) {
    result = { name, status: 'failed', error: error.message }
    try { await shot('failure') } catch (shotError) { evidenceErrors.push(`失败截图：${shotError.message}`) }
    log(`${name}：失败，${error.message}`)
  } finally {
    clearTimeout(timer)
    await context.close()
    const finalCounts = counts()
    if (result?.status === 'passed' && (finalCounts.realBackendRequests || unexpected.length || pageErrors.length || consoleErrors.length)) {
      result = { name, status: 'failed', error: '上下文关闭后的最终核验发现未隔离请求、未知请求或页面异常' }
      log(`${name}：最终边界核验失败，详见请求和异常明细。`)
    }
    results.push({ ...result, ...finalCounts, requests, writes, unexpected, pageErrors, consoleErrors, sources, evidenceErrors, layout, touch })
  }
}

try {
  browser = await chromium.launch({ headless: true, executablePath: process.env.PLAYWRIGHT_CHROMIUM || 'C:/Users/11242/AppData/Local/ms-playwright/chromium-1228/chrome-win64/chrome.exe' })
  await run('month-bounds', async ({ page, goto, shot, writes, noOverflow, layout }) => {
    const sheet = page.locator('.month-sheet'), month = field(page, 'expenseMonth').locator('.month-trigger')
    const reachable = async (locator, label) => {
      const result = await locator.evaluate(element => {
        const box = element.getBoundingClientRect(), hit = document.elementFromPoint(box.x + box.width / 2, box.y + box.height / 2)
        return { x: box.x, y: box.y, width: box.width, height: box.height, viewportWidth: innerWidth, viewportHeight: innerHeight, hit: !!hit && element.contains(hit) }
      })
      assert.ok(result.width > 0 && result.height > 0 && result.x >= -1 && result.y >= -1 && result.x + result.width <= result.viewportWidth + 1 && result.y + result.height <= result.viewportHeight + 1, `${label}超出视口：${JSON.stringify(result)}`)
      assert.equal(result.hit, true, `${label}中心被遮挡，无法点击`)
    }
    const open = async () => {
      await month.click(); await sheet.waitFor()
      await sheet.evaluate(element => Promise.all(element.getAnimations().map(animation => animation.finished)))
      layout.push(await sheet.evaluate(element => ({ viewport: { width: innerWidth, height: innerHeight, dpr: devicePixelRatio }, rootFont: getComputedStyle(document.documentElement).fontSize, sheet: element.getBoundingClientRect().toJSON(), scrollHeight: element.scrollHeight, clientHeight: element.clientHeight })))
    }
    for (const viewport of [{ width: 920, height: 612 }, { width: 390, height: 844 }]) {
      await page.setViewportSize(viewport); await goto('form')
      const initial = await month.innerText()
      await open(); await reachable(sheet, '月份弹层')
      await reachable(page.locator('.month-head'), '月份标题'); await reachable(action(page, 'month-cancel'), '取消')
      await reachable(page.locator('.month-year uni-button').nth(1), '年份入口')
      await reachable(page.locator('[data-month]').first(), '一月'); await reachable(page.locator('[data-month]').last(), '十二月')
      await reachable(action(page, 'month-confirm'), '确认'); await noOverflow(); await shot(`months-${viewport.width}x${viewport.height}`, false)
      await page.locator('.month-year uni-button').nth(1).click()
      await reachable(page.locator('.month-options uni-button').first(), '首个年份'); await reachable(page.locator('.month-options uni-button').last(), '末个年份')
      await shot(`years-${viewport.width}x${viewport.height}`, false)
      await page.locator('.month-options uni-button').first().click()
      await page.locator('[data-month]').first().click(); await page.locator('[data-month]').last().click()
      const chosen = await page.locator('[data-month]').last().getAttribute('data-month')
      await action(page, 'month-confirm').click(); assert.match(await month.innerText(), new RegExp(`${chosen.slice(0, 4)}年12月`))
      await open(); await action(page, 'month-clear').click(); await action(page, 'month-cancel').click()
      assert.match(await month.innerText(), /年12月/, '取消应保留原月份')
      await open(); await action(page, 'month-clear').click(); await action(page, 'month-confirm').click()
      assert.equal(await month.innerText(), initial, '清空并确认应恢复未选状态')
    }
    await page.setViewportSize({ width: 920, height: 320 }); await goto('form'); await open()
    await reachable(sheet, '矮屏月份弹层'); await reachable(page.locator('.month-head'), '矮屏标题'); await reachable(action(page, 'month-cancel'), '矮屏取消')
    const initialPageScroll = await page.evaluate(() => scrollY)
    assert.ok(await sheet.evaluate(element => element.scrollHeight > element.clientHeight), '矮屏应由弹层内部滚动')
    await shot('short-top-920x320', false)
    await sheet.hover(); await page.mouse.wheel(0, 600)
    await page.waitForFunction(() => { const element = document.querySelector('.month-sheet'); return element.scrollTop >= element.scrollHeight - element.clientHeight - 1 })
    await reachable(page.locator('[data-month]').last(), '矮屏十二月'); await reachable(action(page, 'month-confirm'), '矮屏确认')
    await page.locator('[data-month]').last().click(); await shot('short-bottom-920x320', false)
    assert.equal(await page.evaluate(() => scrollY), initialPageScroll, '滚动月份弹层不应滚动背景页面')
    await page.mouse.wheel(0, -600); await page.waitForFunction(() => document.querySelector('.month-sheet').scrollTop === 0)
    await reachable(page.locator('.month-year uni-button').nth(1), '矮屏年份入口'); await reachable(page.locator('[data-month]').first(), '矮屏一月')
    await action(page, 'month-cancel').click(); assert.equal(await sheet.count(), 0)
    assert.equal(writes.length, 0, '月份可用性检查不应提交业务写请求')
  }, permissions, 1.25)
  await run('month-touch', async ({ page, goto, shot, writes, touch }) => {
    const sheet = page.locator('.month-sheet'), cdp = await page.context().newCDPSession(page)
    const open = async viewport => {
      await page.setViewportSize(viewport); await goto('form')
      await field(page, 'expenseMonth').locator('.month-trigger').tap()
      await sheet.evaluate(element => Promise.all(element.getAnimations().map(animation => animation.finished)))
      await page.evaluate(() => {
        window.ph2071TouchEvents = []
        const sheet = document.querySelector('.month-sheet'), mask = document.querySelector('.month-mask')
        for (const [element, listener] of [[sheet, 'sheet'], [mask, 'mask']]) element.addEventListener('touchmove', event => {
          window.ph2071TouchEvents.push({ listener, insideSheet: sheet.contains(event.target), defaultPrevented: event.defaultPrevented, isTrusted: event.isTrusted })
        }, { passive: true })
      })
    }
    const position = () => page.evaluate(() => { const element = document.querySelector('.month-sheet'); return { pageScrollY: scrollY, pageScrollHeight: document.documentElement.scrollHeight, viewportHeight: innerHeight, sheetScrollTop: element.scrollTop, clientHeight: element.clientHeight, scrollHeight: element.scrollHeight, events: window.ph2071TouchEvents } })
    const swipe = async (x, start, end) => {
      await cdp.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x, y: start, id: 1 }] })
      for (let step = 1; step <= 7; step++) {
        await cdp.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [{ x, y: start + (end - start) * step / 7, id: 1 }] })
        await new Promise(resolve => setTimeout(resolve, 24))
      }
      await cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] })
      await page.evaluate(() => new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve))))
    }
    await open({ width: 390, height: 320 })
    const before = await position(), box = await sheet.boundingBox(), x = box.x + box.width / 2, start = box.y + box.height - 45, end = box.y + 45
    assert.ok(before.scrollHeight > before.clientHeight, '触摸场景必须存在实际可滚动内容')
    assert.equal(await sheet.evaluate((element, point) => element.contains(document.elementFromPoint(point.x, point.y)), { x, y: start }), true, '内层触摸起点未命中弹层')
    await swipe(x, start, end)
    const after = await position(); touch.push({ scenario: 'inside-sheet', before, after })
    assert.ok(after.events.length > 0 && after.events.every(event => event.isTrusted && event.insideSheet), '必须收到弹层内原生可信触摸事件')
    assert.ok(after.events.every(event => !event.defaultPrevented), '弹层内触摸被preventDefault，无法原生滚动')
    assert.ok(after.sheetScrollTop > before.sheetScrollTop, '原生触摸未推动弹层内容')
    assert.equal(after.pageScrollY, before.pageScrollY, '内层触摸滚动不应推动背景页面')
    await shot('inside-390x320', false)
    await action(page, 'month-confirm').tap(); assert.equal(await sheet.count(), 0, '触摸滚动后确认按钮不可用')
    await open({ width: 920, height: 320 })
    const maskBefore = await position(), wideBox = await sheet.boundingBox(), maskX = wideBox.x / 2, maskStart = wideBox.y + wideBox.height - 45
    assert.ok(maskBefore.pageScrollHeight > maskBefore.pageScrollY + maskBefore.viewportHeight, '遮罩测试的背景必须仍有向下滚动余量')
    assert.equal(await sheet.evaluate((element, point) => { const target = document.elementFromPoint(point.x, point.y); return !element.contains(target) && target.classList.contains('month-mask') }, { x: maskX, y: maskStart }), true, '遮罩触摸必须命中弹层外空区')
    await swipe(maskX, maskStart, wideBox.y + 45)
    const maskAfter = await position(); touch.push({ scenario: 'outside-mask', before: maskBefore, after: maskAfter })
    assert.ok(maskAfter.events.length > 0 && maskAfter.events.every(event => event.isTrusted && !event.insideSheet && event.defaultPrevented), '遮罩必须阻止原生触摸默认滚动')
    assert.equal(maskAfter.pageScrollY, maskBefore.pageScrollY, '遮罩触摸不应推动背景页面')
    assert.equal(maskAfter.sheetScrollTop, maskBefore.sheetScrollTop, '遮罩触摸不应推动弹层内容')
    await shot('mask-920x320', false)
    assert.equal(writes.length, 0, '触摸验收不应提交业务写请求')
  }, permissions, 1.25, true)
  await run('current-history', async ({ page, state, goto, settle, shot, noOverflow, responseTo }) => {
    state.history = []
    await goto('index'); await noOverflow(); await shot('list-390')
    assert.match(await page.locator('.secondary-page').innerText(), /本笔/)
    assert.match(await page.locator('.secondary-page').innerText(), /同月同类型已确认合计/)
    await goto('detail?id=9941041001')
    await assertMoney(field(page, 'totalAmount').first(), '1000.00')
    await assertMoney(field(snapshot(page, 'current'), 'confirmedTotalAmount'), '1500.00')
    await shot('current-1500-390')
    state.rows[0] = record(); state.rows[1] = record({ id: '9941041002', totalAmount: '500.00' }); state.monthly = monthly(); state.history = history()
    await Promise.all([responseTo('/get'), action(page, 'refresh').click()]); await settle()
    await assertMoney(field(page, 'totalAmount').first(), '1200.00')
    await assertMoney(field(snapshot(page, 'current'), 'confirmedTotalAmount'), '1700.00')
    await assertMoney(field(snapshot(page, 'current'), 'allocatedTotal'), '1700.00')
    assert.match(await snapshot(page, 'current').innerText(), /75(?:\.0+)?%/)
    assert.match(await snapshot(page, 'current').innerText(), /25(?:\.0+)?%/)
    const updated = page.locator('[data-history-id="9941041202"]')
    await assertMoney(field(snapshot(updated, 'before'), 'totalAmount'), '1000.00')
    await assertMoney(field(snapshot(updated, 'before'), 'confirmedTotalAmount'), '1500.00')
    await assertMoney(field(snapshot(updated, 'after'), 'totalAmount'), '1200.00')
    await assertMoney(field(snapshot(updated, 'after'), 'confirmedTotalAmount'), '1700.00')
    const recalculated = page.locator('[data-history-id="9941041201"]')
    await assertMoney(field(snapshot(recalculated, 'before').locator('[data-project-id="9941041101"]'), 'amount'), '850.00')
    await assertMoney(field(snapshot(recalculated, 'after').locator('[data-project-id="9941041101"]'), 'amount'), '1275.00')
    await noOverflow(); await snapshot(page, 'current').scrollIntoViewIfNeeded(); await shot('current-1700-390')
    await page.locator('[data-section="history"] .history-heading').first().scrollIntoViewIfNeeded(); await shot('history-390')
    await page.setViewportSize({ width: 1440, height: 1000 })
    for (const route of ['index', 'form', 'detail?id=9941041001']) {
      await goto(route); await noOverflow()
      const shell = await page.locator('.secondary-page').boundingBox()
      assert.ok(shell && Math.abs(shell.x - (1440 - shell.width) / 2) <= 2, '宽屏页面容器未居中')
      const cards = await page.locator('.secondary-page .zx-card').all()
      for (const card of cards) {
        const box = await card.boundingBox()
        if (box) assert.ok(box.x >= shell.x - 1 && box.x + box.width <= shell.x + shell.width + 1, '宽屏卡片超出页面容器')
      }
      await shot(`${route.split('?')[0]}-1440`)
    }
  })
  await run('calendar-create', async ({ page, state, goto, shot, noOverflow, writes, responseTo, submitFailure, settle }) => {
    await goto('index'); await page.locator('.floating-action__button').click()
    await page.locator('.monthly-form-page').waitFor(); await settle(); await shot('form-390')
    const month = field(page, 'expenseMonth').locator('.month-trigger')
    const initial = await month.innerText()
    await month.click()
    const monthButton = page.locator('[data-month]').nth(9)
    await monthButton.waitFor()
    const chosen = await monthButton.getAttribute('data-month')
    assert.match(chosen, /^\d{4}-10$/)
    assert.match(await monthButton.innerText(), /10月|十月/)
    assert.match(await page.locator('.month-year').innerText(), /\d{4}年/)
    assert.doesNotMatch(await page.locator('body').innerText(), /October|January|Clear|Cancel/)
    await monthButton.click(); assert.equal(await month.innerText(), initial, '尚未确认就改变月份')
    await shot('chinese-month-390')
    await action(page, 'month-cancel').click(); assert.equal(await month.innerText(), initial, '取消改变月份')
    await month.click(); await page.locator(`[data-month="${chosen}"]`).click(); await action(page, 'month-confirm').click()
    const selected = await month.innerText(); assert.match(selected.trim(), new RegExp(`${chosen.slice(0, 4)}年\\s*10月`), '月份确认后应中文展示，提交值仍保持 YYYY-MM')
    await month.click(); await action(page, 'month-clear').click(); await action(page, 'month-cancel').click()
    assert.equal(await month.innerText(), selected, '清空后取消未保留原月份')
    await month.click(); await action(page, 'month-clear').click(); await action(page, 'month-confirm').click()
    assert.equal(await month.innerText(), initial, '清空月份未回到未选状态')
    await month.click(); await page.locator(`[data-month="${chosen}"]`).click(); await action(page, 'month-confirm').click()
    await field(page, 'expenseType').locator('.picker-field').click(); await page.locator('.picker-option').getByText('制造费用', { exact: true }).click()
    const amount = amountInput(page)
    await amount.fill('1.001'); await action(page, 'save').click(); await page.locator('.form-error').waitFor()
    assert.match(await page.locator('.form-error').innerText(), /金额.*2位小数/)
    assert.equal(writes.length, 0, '有效月份和类型下，非法金额仍发送写请求')
    assert.equal(await amount.inputValue(), '1.001'); await shot('invalid-amount-390')
    const largeAmount = '9007199254740993.21'
    await amount.fill(largeAmount); await submitFailure('/create'); await submitFailure('/create')
    assert.equal(writes.length, 2); assert.deepEqual(writes[0], writes[1], '失败重试更换了请求键或载荷')
    assert.equal(writes[0].payload.expenseMonth, chosen); assert.equal(writes[0].payload.expenseType, 'manufacturing')
    assert.equal(writes[0].payload.totalAmount, largeAmount, '大金额在请求中丢失精度'); assert.ok(writes[0].payload.requestId)
    assert.equal(await amount.inputValue(), largeAmount); await noOverflow(); await shot('failure-retained-390')
    state.writeResult = 'success'
    state.onSuccess = () => state.rows.push(record({ id: '9941041999', expenseMonth: chosen, totalAmount: largeAmount, status: 'pending' }))
    await Promise.all([responseTo('/create'), action(page, 'save').click()])
    await page.waitForFunction(() => !location.hash.includes('/monthly-expense/form')); await settle()
    assert.equal(writes.length, 3, '第三次新增点击产生重复写请求')
    assert.deepEqual(writes[2], writes[0], '成功重试未保留相同幂等载荷')
    await goto('detail?id=9941041999'); await assertMoney(field(page, 'totalAmount').first(), largeAmount)
  })
  await run('update-rebase', async ({ page, state, goto, shot, writes, responseTo, submitFailure, settle }) => {
    await goto('form?id=9941041001'); const amount = amountInput(page)
    assert.equal(await amount.inputValue(), '1000.00')
    await amount.fill('1200.00'); await submitFailure('/update'); await submitFailure('/update')
    assert.equal(writes.length, 2); assert.deepEqual(writes[0], writes[1]); assert.equal(writes[0].payload.id, '9941041001')
    assert.equal(writes[0].payload.expectedTotalAmount, '1000.00')
    state.rows[0].totalAmount = '1400.00'
    assert.equal(await amount.inputValue(), '1200.00'); await shot('failure-original-expected-390')
    await Promise.all([responseTo('/get'), action(page, 'restart').click()]); await settle()
    assert.equal(await amount.inputValue(), '1400.00')
    await amount.fill('1450.00'); await submitFailure('/update')
    assert.equal(writes[2].payload.expectedTotalAmount, '1400.00'); assert.notEqual(writes[2].payload.requestId, writes[0].payload.requestId)
    await shot('explicit-rebase-390')
  })
  await run('confirm-false', async ({ page, state, goto, shot, writes, responseTo, submitFailure, settle }) => {
    await goto('detail?id=9941041003')
    await Promise.all([responseTo('/get'), action(page, 'confirm').click()]); await settle()
    assert.match(await page.locator('.secondary-page').innerText(), /200\.00/)
    state.writeResult = 'false'; await submitFailure('/confirm')
    assert.equal(writes[0].payload.id, '9941041003'); assert.equal(writes[0].payload.expectedTotalAmount, '200.00')
    assert.equal(await action(page, 'save').count(), 1, 'false 响应被当成成功并关闭确认区')
    state.writeResult = 'error'; await submitFailure('/confirm'); assert.equal(writes.length, 2); assert.deepEqual(writes[0], writes[1])
    await shot('false-not-success-390')
  })
  await run('destinations', async ({ page, state, goto, shot, noOverflow, responseTo, settle }) => {
    state.monthly = tailMonthly(); state.rows = [record({ totalAmount: '0.02', monthlyTotalAmount: '0.02' })]
    await goto('detail?id=9941041001')
    const current = snapshot(page, 'current')
    assert.equal(await current.locator('[data-project-id]').count(), 4)
    for (let index = 1; index <= 4; index++) {
      const row = current.locator(`[data-project-id="994104110${index}"]`)
      await assertMoney(field(row, 'tailAdjustment'), index <= 2 ? '-0.01' : '0.00')
      await assertMoney(field(row, 'amount'), index <= 2 ? '0.00' : '0.01')
    }
    await assertMoney(field(current, 'allocatedTotal'), '0.02'); await noOverflow(); await shot('negative-tail-390')
    state.monthly = companyMonthly(); state.rows = [record()]
    await Promise.all([responseTo('/get'), action(page, 'refresh').click()]); await settle()
    assert.equal(await current.locator('[data-project-id]').count(), 0)
    assert.match(await current.innerText(), /公司成本/)
    await assertMoney(field(current, 'companyAmount'), '1700.00'); await shot('company-390')
    state.monthly = null
    await Promise.all([responseTo('/get'), action(page, 'refresh').click()]); await settle()
    assert.match(await page.locator('[data-section="current"]').innerText(), /尚无|暂无/)
    assert.equal(await page.locator('[data-section="current"] [data-project-id]').count(), 0)
  })
  await run('query-only-recovery', async ({ page, state, goto, shot, writes, responseTo, settle }) => {
    await goto('index')
    assert.equal(await page.getByText('新增月度费用', { exact: true }).count(), 0)
    assert.equal(await action(page, 'edit').count(), 0); assert.equal(await action(page, 'confirm').count(), 0)
    await goto('detail?id=9941041001')
    assert.equal(await action(page, 'edit').count(), 0); assert.equal(await action(page, 'confirm').count(), 0)
    state.historyFailure = true
    await Promise.all([responseTo('/get'), action(page, 'refresh').click()]); await settle()
    await action(page, 'history-retry').waitFor()
    assert.equal(await page.locator('[data-history-id]').count(), 0, '历史失败仍展示旧结果')
    await shot('history-error-390')
    state.historyFailure = false
    await Promise.all([responseTo('/history-page'), action(page, 'history-retry').click()]); await settle()
    assert.equal(await page.locator('[data-history-id]').count(), 2)
    state.getFailure = true
    await Promise.all([responseTo('/get'), action(page, 'refresh').click()]); await settle()
    assert.equal(await snapshot(page, 'current').count(), 0, '详情读取失败仍展示旧结果')
    await shot('read-error-390')
    state.getFailure = false
    await Promise.all([responseTo('/get'), action(page, 'refresh').click()]); await settle()
    await assertMoney(field(snapshot(page, 'current'), 'confirmedTotalAmount'), '1500.00')
    await goto('form')
    assert.equal(await action(page, 'save').count(), 0, '无新增权限仍可直接进入保存表单')
    assert.match(await page.locator('.secondary-page').innerText(), /无权|权限/)
    assert.equal(writes.length, 0)
  }, ['project:monthly-expense:query'])
  await run('no-query', async ({ page, goto, requests, writes, shot }) => {
    for (const route of ['index', 'detail?id=9941041001', 'form']) {
      await goto(route)
      assert.match(await page.locator('.secondary-page').innerText(), /无权|权限/)
      assert.equal(await action(page, 'save').count(), 0)
    }
    assert.equal(requests.filter(request => request.endpoint.startsWith(base)).length, 0, '无查看权限仍请求业务接口')
    assert.equal(writes.length, 0); await shot('denied-390')
  }, [])
} finally {
  await browser?.close()
  const summary = { total: results.length, passed: results.filter(result => result.status === 'passed').length, failed: results.filter(result => result.status === 'failed').length }
  writeFileSync(new URL(`${reportName}-results.json`, output), JSON.stringify({ time: new Date().toISOString(), target, backend, scenarioFilter, fixtureAuthentication: true, fixtureBusinessResponses: true, realPermissionChainVerified: false, realAccountingVerified: false, miniProgramVerified: false, summary, results }, null, 2))
  log(`PH2-071 隔离浏览器：处理 ${summary.total}，通过 ${summary.passed}，失败 ${summary.failed}；失败原因见逐场景报告。`)
  writeFileSync(new URL(`${reportName}.log`, output), logs.join('\n') + '\n')
}
assert.equal(results.length, scenarioFilter ? 1 : 9, '场景筛选未匹配或执行未覆盖全部 9 个场景')
assert.ok(results.every(result => result.status === 'passed'), 'PH2-071 浏览器验收存在失败，不得标记通过')
