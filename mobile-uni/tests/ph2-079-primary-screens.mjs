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
const first=async path=>{
  const result=await (await api.get(path.replace(/^\//,''),{headers:{Authorization:`Bearer ${token}`}})).json()
  if(result.code!==0)return undefined
  return (result.data?.list||result.data?.records||[])[0]?.id
}
const [planId,contractId,customerId,taskId,costId,freightId,projectId]=await Promise.all([
  first('/project/plan-approval/my-page?pageNo=1&pageSize=10&purchaseOnly=false'),first('/project/mobile/contract/page?pageNo=1&pageSize=10'),first('/project/customer/page?pageNo=1&pageSize=10'),first('/project/mobile/process-task/page?pageNo=1&pageSize=10&category=unfinished'),first('/project/company-cost/page?pageNo=1&pageSize=10'),first('/project/freight/page?pageNo=1&pageSize=10'),first('/project/base/page?pageNo=1&pageSize=10')
])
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

try {
 for(const [path,selector] of [['home','.home-page'],['features','.features-page'],['profile','.profile-page']]){
  await page.goto('about:blank');await page.goto('http://127.0.0.1:5175/#/pages/'+path+'/index',{waitUntil:'networkidle'});
  await page.locator('.business-state--loading').waitFor({state:'hidden'});
  assert.equal(await page.locator(selector).evaluate(el=>getComputedStyle(el).backgroundColor),'rgb(246, 245, 241)');
  await page.screenshot({path:'../docs/verification/ph2-079/pages-'+path+'-index-390.png',fullPage:true,animations:'disabled'});
  console.log(path+'：已结束加载，暖白主题与截图通过');
 }
 await page.goto('about:blank');await page.goto('http://127.0.0.1:5175/#/pages/projects/index',{waitUntil:'networkidle'});
 await page.locator('.business-actions').first().getByText('详情',{exact:true}).click();
 await page.getByText('项目详情',{exact:true}).waitFor();await page.waitForLoadState('networkidle');
 await page.screenshot({path:'../docs/verification/ph2-079/project-detail-back-390.png',fullPage:true,animations:'disabled'});
 assert.deepEqual(errors,[]);assert.deepEqual(blocked,[]);
 console.log('主导航3页加载结束后截图、项目详情截图、业务写请求0、页面异常0。');
 for(const width of [390,1440]){
  await page.setViewportSize({width,height:844});
  await page.goto('about:blank');await page.goto('http://127.0.0.1:5175/#/pages/home/index',{waitUntil:'networkidle'});
  const content=await page.locator('.zx-page-shell').boundingBox(),nav=await page.locator('.bottom-nav').boundingBox();
  assert.ok(content&&nav&&Math.abs(content.width-nav.width)<2&&Math.abs(content.x-nav.x)<2,'底部Tab与首页内容宽度未对齐');
  console.log('底部Tab在'+width+'px与页面内容宽度对齐');
 }
} finally {await browser.close();await api.dispose()}
