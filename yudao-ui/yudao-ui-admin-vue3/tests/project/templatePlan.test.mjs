import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import ts from 'typescript'
for (const [label, path] of [['PC','../../src/views/project/processTemplate/templatePlan.ts'], ['H5','../../../../mobile-h5/src/views/projectBusiness/components/templatePlan.ts']]) {
  test(`${label} 模板计划校验保留整道工费和具体日期`, () => {
    const source = readFileSync(new URL(path, import.meta.url), 'utf8')
    const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
    const m = { exports: {} }; new Function('module','exports', code)(m,m.exports)
    const valid = { initialLaborAmount: '300.00', targetQty: '10', planStartDate: '2026-09-23', planFinishDate: '2026-09-23' }
    const validate = m.exports.validateTemplatePlan
    assert.equal(validate(valid), ''); assert.equal(valid.initialLaborAmount, '300.00')
    assert.equal(validate({ ...valid, initialLaborAmount: '0' }), '')
    for (const bad of [{ initialLaborAmount:'-1' },{ initialLaborAmount:'0.001' },{ targetQty:'0' },{ targetQty:'0.00001' },{ planStartDate:'' },{ planFinishDate:'2026-09-22' },{ planStartDate:'2026-02-30' }]) assert.notEqual(validate({ ...valid,...bad }), '')
    assert.equal(validate({ ...valid, initialLaborAmount: '9999999999999999.99' }), '')
  })
}

test('工序模板不再要求用户填写排序和进度权重', () => {
  const source = readFileSync(new URL('../../src/views/project/processTemplate/index.vue', import.meta.url), 'utf8')
  assert.doesNotMatch(source, /label="排序"/)
  assert.doesNotMatch(source, /label="进度权重\(%\)"/)
  assert.match(source, /sortNo:\s*index \+ 1/)
})
