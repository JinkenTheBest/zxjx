import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import ts from 'typescript'
import { toScaledQuantity } from '../../src/views/project/productOutbound/quantity.mjs'
const source = readFileSync(new URL('../../src/views/project/planApproval/purchaseItems.ts', import.meta.url), 'utf8').replace(/^import.*$/gm, '')
const mod = { exports: {} }
new Function('exports', 'toScaledQuantity', ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText)(mod.exports, toScaledQuantity)
const row = (qty, unitPrice) => ({ id: '1', ownerType: 'COMPANY', materialId: '8', qty, unitPrice })
test('PH2-028 exact cents and integer quantity without rounding', () => {
 assert.equal(mod.exports.purchaseAmount([row('3', '1.23'), row('2.0000', '0.01')]), '3.71')
 for (const qty of ['0.125', '0', '100000000000000']) assert.notEqual(mod.exports.validatePurchaseItems([row(qty)]), '')
 assert.equal(mod.exports.validatePurchaseItems([row('2.0000')]), '')
 for (const price of ['0', '-1', '1.239']) assert.notEqual(mod.exports.validatePurchasePricing([row('2', price)]), '')
 assert.notEqual(mod.exports.validatePurchasePricing([row('2', '9999999999999999.99')]), '')
 assert.notEqual(mod.exports.validatePurchasePricing([row('1', '9999999999999999.99'), row('1','0.01')]), '')
 assert.equal(mod.exports.validatePurchasePricing([row('3','1.23')]), '')
})

