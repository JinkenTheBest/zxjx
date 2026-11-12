// 宿主 5175 UI 验证。所有业务请求均拦截，禁止写入真实库。
// PLAYWRIGHT_MODULE 指向本机已有 playwright 包目录，不下载依赖。
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { mkdirSync } from 'node:fs'
const require = createRequire(import.meta.url)
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || 'playwright')
const browser = await chromium.launch({ headless: true, executablePath: process.env.PLAYWRIGHT_CHROMIUM })
const context = await browser.newContext({ viewport: { width: 390, height: 844 } })
const page = await context.newPage()
const errors = [], writes = []
page.on('pageerror', error => errors.push(error.message))
await context.addInitScript(() => {
  if(location.origin!=='http://127.0.0.1:5175')return
  localStorage.setItem('zxjx-mobile-access-token','ph2-065-fixture')
  localStorage.setItem('zxjx-mobile-tenant-id','166')
  localStorage.setItem('zxjx-mobile-permissions',JSON.stringify(['*:*:*']))
})
const order={ id:'101',status:'DRAFT',virtualFlow:true,orderNo:'WX-测试订单',projectId:'10',projectName:'维修测试项目',vendorId:'12',vendorNameSnapshot:'维修供应商',planApprovalId:'11',planApprovalNo:'计划一',productQtySnapshot:'5',productUnitSnapshot:'台',plannedStartDate:[2026,10,12],items:[{id:'21',itemRole:'INPUT',plannedQuantity:'5',taxIncludedUnitPrice:'10.00',taxRate:'13'},{id:'22',returnOfItemId:'21',itemRole:'OUTPUT',plannedQuantity:'5',taxIncludedUnitPrice:'0',taxRate:'0'}] }
const records={order,vendor:{id:'102',status:'ACTIVE',vendorCode:'V1',vendorName:'维修供应商',contactName:'张工',defaultTaxRate:'13'},issue:{id:'103',status:'DRAFT',virtualFlow:true,orderId:'101',orderNo:order.orderNo,issueNo:'发出一',items:[{orderItemId:'21',quantity:'5'}]},receipt:{id:'104',status:'DRAFT',virtualFlow:true,orderId:'101',orderNo:order.orderNo,receiptNo:'返回一',remark:'返修完成',items:[{orderItemId:'22',itemType:'REPAIRED_RETURN',quantity:'3'},{orderItemId:'21',itemType:'UNUSED_INPUT_RETURN',quantity:'2'}]},reconciliation:{id:'105',status:'DRAFT',virtualFlow:true,orderId:'101',reconciliationNo:'对账一',adjustmentAmount:'-2.00',charges:[{chargeType:'OTHER_ADJUSTMENT',remark:'折让'}]}}
let actionResult=false
await page.route('**/admin-api/**', async route => {
  const request=route.request(), url=new URL(request.url())
  let data
  if(request.method()==='OPTIONS') { await route.fulfill({status:204,headers:{'Access-Control-Allow-Origin':'*','Access-Control-Allow-Headers':'*','Access-Control-Allow-Methods':'*'}});return }
  const match=url.pathname.match(/outsourcing\/(vendor|order|issue|receipt|reconciliation)\/(\w+)$/)
  if(request.method()!=='GET') {writes.push({url:url.pathname,method:request.method(),data:request.postDataJSON()});data=url.pathname.endsWith('/update')?true:actionResult}
  else if(url.pathname.endsWith('/project-product')) data={productQty:'5',productUnit:'台'}
  else if(match) {const row=records[match[1]];data=match[2]==='page'?{list:[row],total:1}:row}
  else if(url.pathname.includes('/plan-approval/page'))data={list:[{id:'11',planNo:'计划一'}],total:1}
  else if(url.pathname.includes('/option'))data=[{id:'10',name:'维修测试项目',projectName:'维修测试项目'}]
  else data=[]
  await route.fulfill({json:{code:0,data,msg:''},headers:{'Access-Control-Allow-Origin':'*'}})
})
const goto=async path=>{await page.goto('about:blank');await page.goto(`http://127.0.0.1:5175/#/pages/outsourcing/${path}`);await page.locator('.form-card,.business-card').first().waitFor()}
const evidence=new URL('../../docs/verification/ph2-065/',import.meta.url)
mkdirSync(evidence,{recursive:true})
try {
  for(const type of ['vendor','order','issue','receipt','reconciliation']){
    await goto(`index?type=${type}`)
    await page.getByText('编辑',{exact:true}).click()
    await page.getByText('保存修改',{exact:true}).waitFor()
    assert.equal(await page.locator('.form-error').count(),0,`${type}回填失败`)
    assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,`${type}横向溢出`)
    if(type==='receipt') {
      assert.equal(await page.locator('input').nth(1).inputValue(),'3')
      assert.equal(await page.locator('input').nth(2).inputValue(),'2')
      await page.screenshot({path:new URL('receipt-edit-390.png',evidence).pathname.replace(/^\/([A-Za-z]:)/,'$1'),fullPage:true})
    }
    if(type==='reconciliation')assert.equal(await page.locator('textarea').first().inputValue(),'折让')
    await Promise.all([page.waitForResponse(r=>r.url().includes('/update')&&r.request().method()==='PUT'),page.getByText('保存修改',{exact:true}).click()])
    await page.waitForFunction(()=>!location.hash.includes('/outsourcing/form'))
    assert.ok(writes.at(-1).url.endsWith(`/${type}/update`))
    if(['issue','receipt','reconciliation'].includes(type))assert.equal(writes.at(-1).data.orderId,undefined)
    console.log(`${type} 编辑回填、更新及手机布局通过`)
  }
  await goto('index?type=order')
  await page.getByText('删除',{exact:true}).click()
  await page.getByText('确认提交',{exact:true}).click()
  await page.getByText('外协操作：请填写操作原因',{exact:true}).waitFor()
  await page.locator('.action-sheet textarea').fill('测试删除原因')
  await page.getByText('确认提交',{exact:true}).click()
  await page.locator('.uni-modal__btn_primary').click()
  await page.getByText('外协操作：服务未确认成功，请刷新核对后重试',{exact:true}).waitFor()
  const first=writes.at(-1)
  assert.equal(first.method,'DELETE');assert.equal(first.data.reason,'测试删除原因')
  assert.equal(await page.locator('.action-sheet textarea').inputValue(),'测试删除原因')
  await page.locator('uni-modal').waitFor({state:'hidden'})
  await page.screenshot({path:new URL('action-failure-390.png',evidence).pathname.replace(/^\/([A-Za-z]:)/,'$1'),fullPage:true})
  actionResult=true
  await page.getByText('确认提交',{exact:true}).click()
  await page.locator('.uni-modal__btn_primary').click()
  await page.waitForFunction(()=>!document.querySelector('.action-sheet'))
  assert.equal(writes.at(-1).data.requestId,first.data.requestId)
  records.order.virtualFlow=false
  await goto('index?type=order')
  assert.equal(await page.getByText('编辑',{exact:true}).count(),0)
  assert.equal(await page.getByText('删除',{exact:true}).count(),0)
  assert.deepEqual(errors,[])
  console.log('原因必填、DELETE请求、失败保留输入、幂等重试、历史只读通过；未调用真实业务接口')
} catch(error) { console.error('页面诊断',await page.locator('body').innerText(), '写请求数',writes.length,'浏览器异常',errors);throw error } finally { await browser.close() }
