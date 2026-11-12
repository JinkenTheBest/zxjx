// 当前5173真实业务只读核验；工序可操作状态不足时只隔离响应，不提交业务写入。
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { mkdirSync } from 'node:fs'
const require = createRequire(import.meta.url)
const { chromium, request } = require(process.env.PLAYWRIGHT_MODULE || 'playwright')
const api = await request.newContext({ baseURL: 'http://127.0.0.1:48080/admin-api/', extraHTTPHeaders: { 'tenant-id': '166' } })
const out = '../../docs/verification/ph2-018'
mkdirSync(out, { recursive: true })
let browser, page
try {
  const login = await (await api.post('system/auth/login', { data: { username: process.env.ZXJX_UI_USERNAME, password: process.env.ZXJX_UI_PASSWORD } })).json()
  assert.equal(login.code, 0, '登录失败')
  const auth = { Authorization: `Bearer ${login.data.accessToken}` }
  const info = await (await api.get('system/auth/get-permission-info', { headers: auth })).json()
  const tasks = await (await api.get('project/process-task/page?pageNo=1&pageSize=10', { headers: auth })).json()
  assert.equal(tasks.code, 0)
  assert.ok(tasks.data.list.length, '实际工序为空')
  const findMenu = (menus, component, base='') => {
    for(const menu of menus || []) {
      const path = menu.path?.startsWith('/') ? menu.path : `${base}/${menu.path || ''}`
      if(menu.component === component) return path
      const child = findMenu(menu.children, component, path)
      if(child) return child
    }
  }
  const processPath = findMenu(info.data.menus, 'project/processTask/index')
  const historyPath = findMenu(info.data.menus, 'project/dispatchHistory/index')
  assert.ok(processPath && historyPath, '真实权限菜单缺少工序或调度入口')
  console.log('实际菜单路径', processPath, historyPath)
  browser = await chromium.launch({ headless:true, executablePath: process.env.PLAYWRIGHT_CHROMIUM })
  const context = await browser.newContext({ viewport: { width:1440, height:1000 } })
  page = await context.newPage()
  page.setDefaultTimeout(25000)
  const writes=[], errors=[]
  page.on('pageerror', error => errors.push(error.message))
  await page.route('**/admin-api/**', async route => {
    if(!['GET','OPTIONS'].includes(route.request().method())) { writes.push(route.request().method()); await route.abort(); return }
    await route.continue()
  })
  await page.goto('http://127.0.0.1:5173/login', { waitUntil:'domcontentloaded' })
  await page.evaluate(async token => {
    const auth = await import('/src/utils/auth.ts')
    auth.setToken(token); auth.setTenantId(166)
  }, {accessToken:login.data.accessToken, refreshToken:login.data.refreshToken})
  await page.goto(`http://127.0.0.1:5173${processPath}`, {waitUntil:'domcontentloaded'})
  await page.locator('.process-task-page').waitFor()
  await page.locator('[data-test^="detail-"]').first().waitFor()
  const text=await page.locator('.process-task-page').innerText()
  assert.match(text,/累计追加工费/); assert.match(text,/工序总工费/)
  await page.waitForFunction(() => [...document.querySelectorAll('.el-loading-mask')].every(el => getComputedStyle(el).display === 'none' || el.getClientRects().length === 0))
  await page.screenshot({path:`${out}/pc-real-list.png`,fullPage:true,animations:'disabled'})
  await page.locator('[data-test^="detail-"]').first().click()
  const detail=page.locator('.el-dialog').filter({hasText:'工序任务详情'})
  await detail.waitFor()
  await detail.getByText('累计追加工费',{exact:true}).waitFor()
  await detail.getByText('工序总工费',{exact:true}).waitFor()
  await page.waitForFunction(() => [...document.querySelectorAll('.el-loading-mask')].every(el => getComputedStyle(el).display === 'none' || el.getClientRects().length === 0))
  await page.screenshot({path:`${out}/pc-real-detail.png`,fullPage:true,animations:'disabled'})
  await detail.locator('[data-test="detail-close"]').click()

  // 实际数据均已结束时，隔离一个已开始且暂停的响应验证表单；绝不保存。
  const actualActionCount=await page.locator('[data-test^="assign-"],[data-test^="reassign-"]').count()
  let fixture=false
  if(!actualActionCount) {
    fixture=true
    await page.route('**/project/process-task/page*', route => route.fulfill({json:{...tasks,data:{...tasks.data,total:1,list:[{...tasks.data.list[0],projectType:'PROCESS',status:'paused',startTime:'2026-10-01 08:00:00'}]}}}))
    await page.reload({waitUntil:'domcontentloaded'})
  }
  await page.locator('[data-test^="assign-"],[data-test^="reassign-"]').first().click()
  const form=page.locator('.el-dialog').filter({has:page.locator('[data-field="additionalLaborAmount"]')})
  const amount=form.getByPlaceholder('选填，不填表示本次不追加工费', { exact: true })
  await amount.fill('-1')
  await form.locator('[data-test="assignment-submit"]').click()
  await form.getByText(/追加工费金额须为非负数/).waitFor()
  assert.equal(await amount.inputValue(),'-1')
  await amount.fill('0')
  await form.getByPlaceholder('请选择当天或未来日期', { exact: true }).waitFor()
  assert.match(await form.innerText(),/未开始|操作当月/)
  await page.waitForFunction(() => [...document.querySelectorAll('.el-loading-mask')].every(el => getComputedStyle(el).display === 'none' || el.getClientRects().length === 0))
  await page.screenshot({path:`${out}/pc-assignment-${fixture?'fixture':'real'}.png`,fullPage:true,animations:'disabled'})
  await form.locator('[data-test="assignment-cancel"]').click()

  await page.goto(`http://127.0.0.1:5173${historyPath}`, {waitUntil:'domcontentloaded'})
  await page.locator('.dispatch-history-page').waitFor()
  await page.locator('[data-test^="dispatch-history-detail-"]').first().waitFor()
  await page.locator('[data-test^="dispatch-history-detail-"]').first().click()
  const history=page.locator('.el-dialog').filter({hasText:'派工历史详情'})
  await history.waitFor()
  await history.getByText('本次追加工费',{exact:true}).waitFor()
  await history.getByText('工费统计月',{exact:true}).waitFor()
  await history.getByText('追加后总工费',{exact:true}).waitFor()
  await page.waitForFunction(() => [...document.querySelectorAll('.el-loading-mask')].every(el => getComputedStyle(el).display === 'none' || el.getClientRects().length === 0))
  await page.screenshot({path:`${out}/pc-real-history.png`,fullPage:true,animations:'disabled'})
  assert.deepEqual(writes,[])
  assert.deepEqual(errors,[])
  console.log(`PH2-018 PC当前5173/48080真实列表及详情、历史费用字段读取通过；派工表单=${fixture?'隔离paused响应样本':'真实可操作任务'}，非法金额保留/0日期显示通过；业务写请求0，页面异常0。未保存工费。`)
} catch(error) {
  if(page) { console.log('PC页面诊断',page.url(),(await page.locator('body').innerText()).slice(-3200)); await page.screenshot({path:`${out}/pc-diagnostic.png`,fullPage:true,animations:'disabled'}) }
  throw error
} finally { await browser?.close(); await api.dispose() }
