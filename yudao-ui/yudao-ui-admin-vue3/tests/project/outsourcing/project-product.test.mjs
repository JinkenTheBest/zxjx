import assert from 'node:assert/strict'
import test from 'node:test'
import { readFileSync } from 'node:fs'
import ts from 'typescript'
import * as Vue from 'vue'

function formHarness(getProject = async id => ({ id, productName: '', productQty: '5', productUnit: '件' })) {
  const file = new URL('../../../src/views/project/outsourcing/order/OrderForm.vue', import.meta.url)
  const source = readFileSync(file, 'utf8').match(/<script[^>]*setup[^>]*>([\s\S]*?)<\/script>/)[1]
    .replace(/^import[\s\S]*?from ['"][^'"]+['"]\s*;?/gm, '')
  const code = ts.transpileModule(source, { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS } }).outputText
  const params = { ref: Vue.ref, reactive: Vue.reactive, computed: Vue.computed, watch: Vue.watch, onBeforeUnmount: () => {}, defineOptions: () => {}, defineExpose: () => {}, defineEmits: () => () => {},
    useMessage: () => ({ success() {}, warning() {} }),
    ProjectOutsourcingOrderApi: { getProjectProduct: getProject },
    ProjectOutsourcingVendorApi: { getVendorPage: async () => ({ list: [] }) },
    ProjectMaterialApi: { getMaterialPage: () => { throw Error('不应查询物料') } } }
  return new Function(...Object.keys(params), `${code};return { formData, resetForm, normalizeLongFields, buildOrderSaveData, validateOrderItems, handleProjectChange, submitForm, formRef, projectProduct, productLoading, productError, itemErrorMessage };`)(...Object.values(params))
}

test('PH2-039 无名称项目产品不要求物料ID，用户送修一行由系统关联返回', async () => {
  const form = formHarness(); form.resetForm()
  await form.handleProjectChange('9007199254740993')
  Object.assign(form.formData, { orderNo: 'R-1', planApprovalId: '2', vendorId: '3' })
  assert.doesNotThrow(() => form.normalizeLongFields())
  const data = form.buildOrderSaveData()
  assert.equal(data.projectId, '9007199254740993')
  assert.equal(data.items.length, 2)
  assert.equal(data.items[1].returnOfItemId, data.items[0].id)
  for (const item of data.items) assert.equal('materialId' in item, false)
  assert.equal(form.validateOrderItems(data.orderType, data.items), undefined)
})

test('PH2-039 项目切换忽略旧产品响应，失败保留输入并阻止保存', async () => {
  let resolveOld
  const form = formHarness(id => id === '1' ? new Promise(resolve => { resolveOld = resolve }) :
    id === '2' ? Promise.resolve({ productName: '新项目产品', productQty: '8' }) : Promise.reject(Error('SQL internal stack')))
  form.resetForm()
  const pending = form.handleProjectChange('1')
  assert.equal(form.productLoading.value, true)
  await form.handleProjectChange('2')
  resolveOld({ productName: '旧产品', productQty: '5' }); await pending
  assert.equal(form.projectProduct.value.productName, '新项目产品')
  form.formData.items[0].plannedQuantity = '5'
  await form.handleProjectChange('3')
  assert.equal(form.projectProduct.value, undefined)
  assert.match(form.productError.value, /外协项目产品加载失败/)
  assert.doesNotMatch(form.productError.value, /SQL/)
  await form.submitForm()
  assert.match(form.itemErrorMessage.value, /外协项目产品加载失败/)
  assert.equal(form.formData.items[0].plannedQuantity, '5')
  await form.handleProjectChange(undefined)
  assert.equal(form.productLoading.value, false)
})
