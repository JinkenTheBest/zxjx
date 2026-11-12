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
const output=new URL('../../docs/verification/ph2-079/',import.meta.url);mkdirSync(output,{recursive:true})
const queryFor=path=>{
  if(path.startsWith('pages/applications'))return `kind=plan${path.endsWith('/detail')&&planId?`&id=${planId}`:''}`
  if(path==='pages/contracts/detail')return contractId?`id=${contractId}`:''
  if(path==='pages/customers/detail')return customerId?`id=${customerId}`:''
  if(path==='pages/my-processes/detail')return taskId?`id=${taskId}`:''
  if(path==='pages/work-reports/form')return taskId?`taskId=${taskId}`:''
  if(path==='pages/company-cost/detail')return costId?`id=${costId}`:''
  if(path==='pages/freight/detail')return freightId?`id=${freightId}`:''
  if(path.startsWith('pages/repair-labor/')&&!path.endsWith('/index'))return projectId?`projectId=${projectId}`:''
  if(path.startsWith('pages/outsourcing'))return 'type=order'
  return ''
}
const routes=JSON.parse(readFileSync(new URL('../src/pages.json',import.meta.url),'utf8')).pages.map(x=>x.path).filter(x=>!['pages/home/index','pages/login/index','pages/features/index','pages/foundation/index','pages/profile/index'].includes(x))
try{
  for(const path of ['pages/home/index','pages/features/index','pages/profile/index']){
    await page.goto(`http://127.0.0.1:5175/#/${path}`,{waitUntil:'networkidle'})
    await page.locator('.business-state--loading').waitFor({state:'hidden'})
    const shell=page.locator(path.includes('/home/')?'.home-page':path.includes('/features/')?'.features-page':'.profile-page')
    assert.equal(await shell.evaluate(el=>getComputedStyle(el).backgroundColor),'rgb(246, 245, 241)',`${path}主导航页与二级页背景不一致`)
    assert.equal(await shell.evaluate(el=>getComputedStyle(el).backgroundImage),'none',`${path}仍有旧画布渐变`)
    assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,`${path}横向溢出`)
    await page.screenshot({path:fileURLToPath(new URL(`${path.replaceAll('/','-')}-390.png`,output)),fullPage:true,animations:'disabled'})
  }
  for(const path of routes){
    await page.goto('about:blank');await page.goto(`http://127.0.0.1:5175/#/${path}?${queryFor(path)}`,{waitUntil:'networkidle'})
    await page.locator('.page-header').waitFor()
    const shell=page.locator('.secondary-page')
    assert.equal(await shell.count(),1,`${path}未覆盖用户确认的二级页面样式`)
    assert.equal(await shell.evaluate(el=>getComputedStyle(el).backgroundColor),'rgb(246, 245, 241)',`${path}未使用暖白画布`)
    for(const surface of await page.locator('.secondary-page .zx-card').all()) assert.equal(await surface.evaluate(el=>getComputedStyle(el).boxShadow),'none',`${path}仍使用重卡片阴影`)
    for(const list of await page.locator('.record-list').all()) {
      const records=list.locator(':scope > .business-card,:scope > .contract-card,:scope > .record-card')
      if(await records.count()>1){
        const first=await records.nth(0).boundingBox(),second=await records.nth(1).boundingBox()
        assert.ok(first&&second&&second.y-first.y-first.height>=10&&second.y-first.y-first.height<=18,`${path}记录间距不在10～18px范围`)
      }
    }
    for(const className of ['detail-hero','customer-hero','project-hero','cost-intro','customer-intro','repair-intro','freight-intro','report-intro','form-intro']) {
      for(const hero of await page.locator(`.secondary-page .${className}`).all()) assert.equal(await hero.evaluate(el=>getComputedStyle(el).backgroundImage),'none',`${path}仍有装饰渐变 ${className}`)
    }
    assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,`${path}横向溢出`)
    const body=await page.locator('body').innerText()
    assert.ok(!body.includes('approved')&&!body.includes('outsourcing'),`${path}英文枚举泄露`)
    const state=body.includes('失败')||body.includes('缺少')||body.includes('缺失')?'错误或缺少业务上下文':body.includes('暂无')?'空态':'有数据/表单'
    const result={path,state,width:390};results.push(result);console.log(`${path}：${state}，无横向溢出`)
    await page.screenshot({path:fileURLToPath(new URL(`${path.replaceAll('/','-')}-390.png`,output)),fullPage:true})
    if(path==='pages/applications/form'){
      const picker=page.locator('.picker-field:not(.picker-field--disabled)').first()
      await picker.click()
      const mask=page.locator('.picker-mask');await mask.waitFor()
      const box=await mask.boundingBox()
      assert.ok(box&&Math.abs(box.y)<1&&Math.abs(box.height-844)<1,'选择弹层未覆盖手机视口')
      await page.screenshot({path:fileURLToPath(new URL('application-picker-390.png',output)),fullPage:true})
      await page.locator('.picker-sheet__cancel').click()
      await mask.waitFor({state:'hidden'})
    }
    if(path==='pages/company-cost/index'){
      const trigger=page.locator('.date-picker__trigger').first()
      const initial=await trigger.innerText()
      await trigger.click();await page.locator('.calendar-sheet').waitFor()
      const calendar=page.locator('.calendar-sheet')
      assert.match(await calendar.locator('.calendar-month__title').innerText(),/\d{4}年\s*\d+月/,'日历月份未中文化')
      assert.equal(await calendar.locator('.calendar-week').innerText(),'一\n二\n三\n四\n五\n六\n日')
      assert.doesNotMatch(await calendar.innerText(),/October|Monday|Clear|Today/)
      await calendar.locator('.calendar-month__title').click();await calendar.locator('.calendar-options').waitFor()
      await calendar.locator('.calendar-options .active').click();await calendar.getByText('10月',{exact:true}).click()
      const day=calendar.locator('.calendar-days uni-button:not([disabled]):not(.calendar-day--outside)').first()
      const chosen=await day.getAttribute('aria-label');assert.ok(chosen)
      await day.click();assert.equal(await trigger.innerText(),initial,'选日未确认即改变字段')
      await page.screenshot({path:fileURLToPath(new URL('chinese-calendar-390.png',output)),animations:'disabled'})
      await calendar.getByText('取消',{exact:true}).click();assert.equal(await trigger.innerText(),initial,'取消改变日期')
      await trigger.click();await page.locator('.calendar-sheet').waitFor()
      await page.locator('.calendar-days uni-button:not([disabled]):not(.calendar-day--outside)').first().click()
      const selected=await page.locator('.calendar-days .calendar-day--selected').getAttribute('aria-label')
      await page.locator('.calendar-confirm').click();assert.equal((await trigger.innerText()).trim(),selected,'确认日期未回写原字段')
      await trigger.click();await page.getByText('清空',{exact:true}).click();await page.locator('.calendar-confirm').click()
      assert.equal((await trigger.innerText()).trim(),'不限','清空筛选日期失效')
    }
    if(path==='pages/repair-labor/form'){
      const trigger=page.locator('.date-picker__trigger').first()
      if(await trigger.count()){
        await trigger.click();await page.locator('.calendar-sheet').waitFor()
        const past=page.locator('.calendar-days uni-button[disabled]').first()
        assert.ok(await past.count(),'维修工费日历未保留今天之前禁用限制')
        await page.screenshot({path:fileURLToPath(new URL('repair-calendar-range-390.png',output)),animations:'disabled'})
        await page.locator('.calendar-head').getByText('取消',{exact:true}).click()
      }
    }
    if(path==='pages/work-reports/index'&&await page.locator('.business-state--empty').count()){
      const filter=await page.locator('.filter-card').boundingBox(),empty=await page.locator('.business-state--empty').boundingBox()
      assert.ok(filter&&empty&&empty.y-filter.y-filter.height>=8&&empty.y-filter.y-filter.height<=24,'报工空态未按正常卡片间距接在筛选下方')
      const action=await page.locator('.floating-action__button').boundingBox(),nav=await page.locator('.bottom-nav').boundingBox()
      assert.ok(empty&&action&&nav&&empty.y+empty.height<action.y&&action.y+action.height<=nav.y,'报工空态或悬浮按钮与底栏重叠')
    }
    if(path==='pages/applications/index'){
      assert.equal(await page.locator('.application-tabs uni-button').first().evaluate(el=>getComputedStyle(el,'::after').borderTopWidth),'0px','切换按钮仍有系统默认边框')
      const action=page.locator('.floating-action__button');await action.waitFor()
      assert.match(await action.innerText(),/新建计划申请/,'动态新建按钮名称不正确')
      const before=await action.boundingBox();assert.ok(before&&before.y>700,'新建按钮未固定在手机底部')
      assert.equal(await page.locator('.page-header uni-button').count(),1,'标题栏应只保留返回键')
      await page.evaluate(()=>window.scrollTo(0,document.body.scrollHeight));const after=await action.boundingBox()
      assert.ok(after&&Math.abs(after.y-before.y)<1,'滚动后悬浮按钮发生位移')
      await action.click();await page.getByText('保存申请草稿',{exact:true}).waitFor()
    }
    if(path==='pages/projects/index'){
      const create=page.locator('.floating-action__button');await create.waitFor()
      const box=await create.boundingBox();assert.ok(box&&box.y>700,'项目新建按钮仍在列表上方')
      await create.click();await page.locator('.page-header__title').filter({hasText:'新建项目'}).waitFor()
      assert.equal(await page.getByText('返回项目列表',{exact:true}).count(),0,'新建项目表单仍有大块返回按钮')
      assert.equal(await page.locator('.floating-action__button').count(),0,'表单仍显示列表新建按钮')
      await page.screenshot({path:fileURLToPath(new URL('project-create-back-390.png',output)),fullPage:true,animations:'disabled'})
      await page.locator('.page-header__back').click();await page.getByText('项目档案',{exact:true}).waitFor()
      const detailButton=page.locator('.business-actions').first().getByText('详情',{exact:true})
      if(await detailButton.count()){
        await detailButton.click();await page.getByText('项目详情',{exact:true}).waitFor()
        await page.waitForLoadState('networkidle')
        assert.equal(await page.getByText('返回项目列表',{exact:true}).count(),0,'仍有大块返回列表按钮')
        await page.screenshot({path:fileURLToPath(new URL('project-detail-back-390.png',output)),fullPage:true,animations:'disabled'})
        await page.locator('.page-header__back').click();await page.getByText('项目档案',{exact:true}).waitFor()
      }
      const editButton=page.locator('.business-actions').first().getByText('编辑',{exact:true})
      if(await editButton.count()){
        await editButton.click();await page.locator('.page-header__title').filter({hasText:'编辑项目'}).waitFor()
        assert.ok(await page.locator('.date-picker__trigger').count(),'项目编辑未接入中文日期选择')
        await page.screenshot({path:fileURLToPath(new URL('project-edit-390.png',output)),fullPage:true,animations:'disabled'})
        await page.locator('.page-header__back').click()
      }
    }
    if(['pages/technical/index','pages/process-templates/index','pages/process-tasks/index'].includes(path)){
      const names={ 'pages/technical/index':['新增技术准备','技术准备详情'], 'pages/process-templates/index':['新增工序模板','工序模板详情'], 'pages/process-tasks/index':['从模板生成工序','工序详情'] }
      const create=page.locator('.floating-action__button')
      if(await create.count()){
        await create.click();await page.locator('.page-header__title').filter({hasText:names[path][0]}).waitFor()
        assert.equal(await page.locator('.floating-action__button').count(),0,'内部表单仍显示列表新建按钮')
        assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,'内部表单横向溢出')
        await page.screenshot({path:fileURLToPath(new URL(`${path.replaceAll('/','-')}-create-390.png`,output)),fullPage:true,animations:'disabled'})
        await page.locator('.page-header__back').click();await create.waitFor()
      }
      const detailButton=page.locator('.business-actions').first().getByText('详情',{exact:true})
      if(await detailButton.count()){
        if(path==='pages/process-tasks/index') await page.screenshot({path:fileURLToPath(new URL('quiet-process-list-390.png',output)),animations:'disabled'})
        await detailButton.click();await page.locator('.page-header__title').filter({hasText:names[path][1]}).waitFor()
        assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,'内部详情横向溢出')
        if(path==='pages/process-tasks/index'){
          const progress=page.locator('.process-progress--summary');await progress.waitFor()
          assert.equal(await page.getByText('执行安排',{exact:true}).count(),1)
          assert.equal(await page.getByText('工费与权重',{exact:true}).count(),1)
          await page.screenshot({path:fileURLToPath(new URL('quiet-process-detail-390.png',output)),animations:'disabled'})
        }
        await page.screenshot({path:fileURLToPath(new URL(`${path.replaceAll('/','-')}-detail-390.png`,output)),fullPage:true,animations:'disabled'})
        await page.locator('.page-header__back').click()
      }
    }
    if(path==='pages/contracts/index'){
      const create=page.locator('.floating-action__button')
      if(await create.count()){
        await create.click();await page.locator('.sheet-mask').waitFor()
        assert.equal(await page.locator('.form-sheet').evaluate(el=>getComputedStyle(el).boxShadow),'none')
        await page.screenshot({path:fileURLToPath(new URL('quiet-contract-form-390.png',output)),fullPage:true,animations:'disabled'})
        await page.locator('.form-sheet__head').getByText('关闭',{exact:true}).click()
      }
    }
  }
  for(const query of ['pages/applications/index?kind=cost','pages/applications/index?kind=material','pages/applications/index?kind=purchase','pages/applications/form?kind=material','pages/applications/form?kind=purchase','pages/outsourcing/index?type=vendor','pages/outsourcing/index?type=issue','pages/outsourcing/index?type=receipt','pages/outsourcing/index?type=reconciliation','pages/outsourcing/form?type=vendor','pages/outsourcing/form?type=issue','pages/outsourcing/form?type=receipt','pages/outsourcing/form?type=reconciliation','pages/acceptances/index?mode=record']) {
    await page.goto('about:blank');await page.goto(`http://127.0.0.1:5175/#/${query}`,{waitUntil:'networkidle'})
    assert.equal(await page.locator('.secondary-page').evaluate(el=>getComputedStyle(el).backgroundColor),'rgb(246, 245, 241)',`${query}业务分支仍是旧背景`)
    assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,`${query}业务分支溢出`)
    await page.screenshot({path:fileURLToPath(new URL(`${query.replaceAll(/[/?=]/g,'-')}-390.png`,output)),fullPage:true,animations:'disabled'})
  }
  for(const width of [375,430,1440]){
    await page.setViewportSize({width,height:844})
    for(const path of ['pages/applications/index','pages/applications/detail','pages/applications/form','pages/process-tasks/index','pages/projects/index']){
      await page.goto('about:blank');await page.goto(`http://127.0.0.1:5175/#/${path}?${queryFor(path)}`,{waitUntil:'networkidle'})
      assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,`${path} ${width}横向溢出`)
      await page.screenshot({path:fileURLToPath(new URL(`${path.replaceAll('/','-')}-${width}.png`,output)),fullPage:true})
    }
  }
  assert.deepEqual(blocked,[],'页面触发了禁止的业务写请求')
  assert.deepEqual(errors,[],'页面产生运行异常')
  writeFileSync(new URL('page-coverage.json',output),JSON.stringify({results,mobileWidths:[375,390,430],desktopWidth:1440,errors,blocked},null,2))
  console.log(`完成${routes.length}个注册二级页面读取核验；申请列表/详情/表单、工序列表与项目列表4种宽度通过；业务写请求0，页面异常0。缺少业务上下文的详情只验证错误态，不能作为完整详情验收。`)
}finally{await browser.close();await api.dispose()}
