// 只读宿主 UI 核验；凭据从环境变量读取，禁止业务写请求。
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { readFileSync, mkdirSync, writeFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
const require=createRequire(import.meta.url)
const {chromium,request}=require(process.env.PLAYWRIGHT_MODULE||'playwright')
const api=await request.newContext({baseURL:'http://127.0.0.1:48080/admin-api/',extraHTTPHeaders:{'tenant-id':'166'}})
const login=await (await api.post('system/auth/login',{data:{username:process.env.ZXJX_UI_USERNAME,password:process.env.ZXJX_UI_PASSWORD}})).json()
assert.equal(login.code,0,`只读页面登录失败：${login.msg}`)
const token=login.data.accessToken
const permissionInfo=await(await api.get('system/auth/get-permission-info',{headers:{Authorization:`Bearer ${token}`}})).json()
assert.equal(permissionInfo.code,0,'页面权限快照读取失败')
const browser=await chromium.launch({headless:true,executablePath:process.env.PLAYWRIGHT_CHROMIUM})
const context=await browser.newContext({viewport:{width:390,height:844}})
await context.addInitScript(({token,permissions})=>{
  if(location.origin!=='http://127.0.0.1:5175')return
  localStorage.setItem('zxjx-mobile-access-token',token)
  localStorage.setItem('zxjx-mobile-tenant-id','166')
  localStorage.setItem('zxjx-mobile-permissions',JSON.stringify(permissions))
}, {token,permissions:permissionInfo.data.permissions})
const page=await context.newPage(), errors=[],blocked=[],results=[]
page.on('pageerror',e=>errors.push(e.message))
await page.route('**/admin-api/**',async route=>{
  if(!['GET','OPTIONS'].includes(route.request().method())){blocked.push(route.request().url().split('/admin-api/')[1]);await route.abort();return}
  await route.continue()
})


const result=await(await api.get('project/dashboard/summary',{headers:{Authorization:'Bearer '+token}})).json()
assert.equal(result.code,0,'驾驶舱真实数据读取失败')
const summary=result.data
let mode='real',noPermission=false,requests=0
await page.route('**/system/auth/get-permission-info',async route=>{
 const response=await route.fetch();const data=await response.json()
 if(noPermission)data.data.permissions=data.data.permissions.filter(p=>!['*:*:*','project:dashboard:query'].includes(p))
 await route.fulfill({response,json:data})
})
await page.route('**/project/dashboard/summary',async route=>{
 requests++
 if(mode==='real'){await route.continue();return}
 if(mode==='error'){await route.fulfill({json:{code:500,msg:'驾驶舱图表测试：读取失败'}});return}
 const data={...summary}
 if(mode==='large') { await route.fulfill({json:{code:0,data:{...data,projectCount:1000,inProgressProjectCount:200,overdueProjectCount:150}}});return }
 for(const key of ['totalReceivedAmount','totalCostAmount','unreceivedAmount','projectCount','inProgressProjectCount','overdueProjectCount','averageProgressPercent'])data[key]=mode==='zero'?0:null
 await route.fulfill({json:{code:0,data}})
})
const openHome=async width=>{
 await page.setViewportSize({width,height:844})
 await page.goto('about:blank');await page.goto('http://127.0.0.1:5175/#/pages/home/index',{waitUntil:'networkidle'})
}
try{
 for(const width of [375,390,430,1440]){
  await openHome(width);await page.locator('.fund-chart').waitFor()
  assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,'驾驶舱横向溢出')
  const labels=await page.locator('.cockpit-money').innerText()
  assert.ok(labels.includes('累计回款')&&labels.includes('累计成本'))
  const tracks=await page.locator('.fund-chart__track').all()
  const widths=await Promise.all(tracks.map(el=>el.evaluate(e=>e.getBoundingClientRect().width)))
  assert.ok(Math.abs(widths[0]-widths[1])<1,'回款成本刻度宽度不一致')
  const fill=page.locator('.fund-chart__track > uni-view').nth(1)
  const actual=await fill.evaluate(e=>e.getBoundingClientRect().width/e.parentElement.getBoundingClientRect().width)
  const expected=Number(summary.totalCostAmount)/Math.max(Number(summary.totalCostAmount),Number(summary.totalReceivedAmount))
  assert.ok(Math.abs(actual-expected)<.01,'成本柱与服务端金额比例不一致')
  await page.screenshot({path:'../docs/verification/ph2-079/dashboard-real-'+width+'.png',fullPage:true,animations:'disabled'})
 }
 mode='zero';await openHome(390);await page.locator('.fund-chart').waitFor()
 for(const fill of await page.locator('.fund-chart__track > uni-view,.project-chart__track > uni-view').all())assert.equal(await fill.evaluate(e=>e.getBoundingClientRect().width),0,'零值出现假柱')
 assert.ok((await page.locator('.ring-center').innerText()).includes('0%'))
 mode='missing';await openHome(390);await page.locator('.fund-chart').waitFor()
 assert.ok((await page.locator('.cockpit-money').innerText()).includes('—'),'缺失金额未明确显示')
 assert.ok((await page.locator('.ring-center').innerText()).includes('—'),'缺失进度伪装0%')
 mode='large';await openHome(390);await page.locator('.project-chart').waitFor()
 for(const row of await page.locator('.project-chart__row').all()) {
   const number=row.locator('uni-text').nth(1)
   const bounds=await number.evaluate(el=>{const range=document.createRange();range.selectNodeContents(el);const rect=range.getBoundingClientRect();return {right:rect.right,height:rect.height}})
   const track=await row.locator('.project-chart__track').boundingBox()
   assert.ok(track&&bounds.right<=track.x,'三位及以上项目数量与柱条重叠')
 }
 mode='error';await openHome(390);await page.locator('.cockpit-state--error').waitFor()
 assert.equal(await page.locator('.fund-chart').count(),0,'错误显示假成功图表')
 mode='real';await page.getByText('重新加载',{exact:true}).click();await page.locator('.fund-chart').waitFor()
 noPermission=true;const before=requests;await openHome(390)
 assert.equal(await page.locator('.home-dashboard').count(),0,'无权限仍显示驾驶舱')
 assert.equal(requests,before,'无权限仍请求驾驶舱数据')
 assert.deepEqual(errors,[]);assert.deepEqual(blocked,[])
 console.log('真实汇总4种宽度、等刻度/比例、零值、缺失、错误重试、无权限不请求通过。数据异常与权限覆盖为隔离浏览器响应夹具；业务写请求0。')
}finally{await browser.close();await api.dispose()}
