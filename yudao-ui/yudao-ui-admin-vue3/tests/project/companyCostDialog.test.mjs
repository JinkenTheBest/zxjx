import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { JSDOM } from '../../../../mobile-h5/node_modules/jsdom/lib/api.js'
import ts from 'typescript'
import { parse, compileScript } from 'vue/compiler-sfc'
const dom = new JSDOM('<!doctype html><html><body></body></html>', { url: 'http://127.0.0.1:5173' })
for (const key of ['window', 'document', 'navigator', 'HTMLElement', 'HTMLInputElement', 'HTMLTextAreaElement', 'Element', 'SVGElement', 'Node', 'NodeFilter', 'MutationObserver', 'Event', 'CustomEvent', 'FocusEvent', 'KeyboardEvent', 'MouseEvent', 'getComputedStyle']) Object.defineProperty(globalThis, key, { value: dom.window[key], configurable: true })
test.after(() => dom.window.close())
globalThis.requestAnimationFrame = callback => setTimeout(callback, 0)
globalThis.cancelAnimationFrame = clearTimeout
globalThis.ResizeObserver = class { observe() {} unobserve() {} disconnect() {} }
const vue = await import('vue')
const { default: ElementPlus } = await import('element-plus')
const require = createRequire(import.meta.url)
const root = new URL('../../src/', import.meta.url)
const stub = { render: () => vue.h('span') }
let state
const api = { create: async () => '1' }
const dependencies = {
  '@/utils/is': { isNumber: value => typeof value === 'number' },
  '@/utils/permission': { checkPermi: () => true },
  '@/components/ProjectSelect/index.vue': { __esModule: true, default: stub },
  '@/api/project/companyCost': { CompanyCostApi: api }
}
function evaluate(source) {
  const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020, esModuleInterop: true } }).outputText
  const module = { exports: {} }
  const names = ['useSlots','computed','useAttrs','ref','unref','watch','nextTick','reactive']
  new Function('require','module','exports','useMessage',...names,code)(name => dependencies[name] || (name === 'vue' ? vue : require(name)), module, module.exports, () => ({ success() {} }), ...names.map(name => vue[name]))
  return module.exports
}
dependencies['@/utils/propTypes'] = evaluate(readFileSync(new URL('utils/propTypes.ts', root), 'utf8'))
const actualUse = evaluate(readFileSync(new URL('views/project/companyCost/useCompanyCostForm.ts', root), 'utf8')).useCompanyCostForm
dependencies['./useCompanyCostForm'] = { useCompanyCostForm: (...args) => { state = actualUse(...args); return state } }
function component(path) {
  const filename = new URL(path, root).pathname
  const { descriptor } = parse(readFileSync(new URL(path, root), 'utf8'), { filename })
  return evaluate(compileScript(descriptor, { id: path, inlineTemplate: true }).content).default
}
const Dialog = component('components/Dialog/src/Dialog.vue')
const CompanyCostForm = component('views/project/companyCost/CompanyCostForm.vue')
const flush = async () => { await vue.nextTick(); await new Promise(resolve => setTimeout(resolve, 30)); await vue.nextTick() }
test('PH2-047 真实表单与共享Dialog：保存期间关闭/遮罩不丢失，空闲可关闭', async () => {
  const target=document.createElement('div'); document.body.append(target)
  const app=vue.createApp(CompanyCostForm); app.use(ElementPlus); app.component('Dialog',Dialog)
  app.component('Icon',{ props:['icon'],setup:props=>()=>vue.h('button',{'data-icon':props.icon},props.icon) })
  app.mount(target)
  try {
    state.open(); await flush()
    assert.ok(document.body.textContent.includes('费用类型'))
    assert.ok(document.body.textContent.includes('用途'))
    assert.equal(document.querySelector('input[type="file"]'),null)
    const close=()=>document.querySelector('[data-icon="ep:close"]').dispatchEvent(new MouseEvent('click',{bubbles:true}))
    state.saving.value=true; await flush(); close(); await flush(); assert.equal(state.visible.value,true)
    const overlay=document.querySelector('.el-overlay-dialog')
    for(const type of ['mousedown','mouseup','click']) overlay.dispatchEvent(new MouseEvent(type,{bubbles:true}))
    await flush(); assert.equal(state.visible.value,true)
    state.saving.value=false; await flush(); close(); await flush(); assert.equal(state.visible.value,false)
  } finally { app.unmount(); target.remove() }
})