import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import ts from 'typescript'
import { parse } from 'vue/compiler-sfc'

const api = ts.createSourceFile('purchaseInbound.ts', readFileSync(new URL('../../src/api/project/purchaseInbound/index.ts', import.meta.url), 'utf8'), ts.ScriptTarget.Latest, true)
const { descriptor } = parse(readFileSync(new URL('../../src/views/project/material/inbound/PurchaseInboundForm.vue', import.meta.url), 'utf8'))
const form = ts.createSourceFile('PurchaseInboundForm.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const virtualPath = fileURLToPath(new URL('./__purchaseInboundNullability.ts', import.meta.url)).replaceAll('\\', '/')

function findOne(source, predicate) {
  const found = []
  function visit(node) {
    if (predicate(node)) found.push(node)
    ts.forEachChild(node, visit)
  }
  visit(source)
  assert.equal(found.length, 1, 'Expected exactly one current declaration or call')
  return found[0]
}

const namedVariable = (source, name) => findOne(source, node => ts.isVariableDeclaration(node) && ts.isIdentifier(node.name) && node.name.text === name)
const apiObject = namedVariable(api, 'PurchaseInboundApi').initializer
const planItems = findOne(apiObject, node => ts.isPropertyAssignment(node) && node.name.getText(api) === 'planItems').initializer
const loadCapacity = namedVariable(form, 'loadCapacity')
const call = findOne(loadCapacity, node => ts.isCallExpression(node) && node.expression.getText(form) === 'PurchaseInboundApi.planItems')

// This checks the actual argument contract with installed Vue types, not the whole application.
// The API parameters and form declarations are read from source; only the unused return is unknown.
function checkContract(forceNull = false) {
  const declarations = ['PurchaseOwnerType', 'PurchaseInboundItem', 'PurchaseInbound'].map(name =>
    findOne(api, node => (ts.isInterfaceDeclaration(node) || ts.isTypeAliasDeclaration(node)) && node.name.text === name).getText(api)
  )
  const state = ['form', 'selectedOwner', 'isCompany'].map(name => `const ${namedVariable(form, name).getText(form)}`)
  const args = call.arguments.map((arg, index) => forceNull && index === 1 ? 'null' : arg.getText(form))
  const source = [
    "import { reactive, ref, computed } from 'vue'",
    ...declarations,
    ...state,
    `declare const PurchaseInboundApi: { planItems: (${planItems.parameters.map(parameter => parameter.getText(api)).join(', ')}) => unknown }`,
    `${call.expression.getText(form)}(${args.join(', ')})`
  ].join('\n')
  const options = {
    strict: true, noEmit: true, types: [], skipLibCheck: true,
    target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.NodeNext, moduleResolution: ts.ModuleResolutionKind.NodeNext
  }
  const host = ts.createCompilerHost(options)
  const readSource = host.getSourceFile.bind(host)
  host.getSourceFile = (name, languageVersion, onError, shouldCreateNewSourceFile) => name === virtualPath
    ? ts.createSourceFile(name, source, languageVersion, true)
    : readSource(name, languageVersion, onError, shouldCreateNewSourceFile)
  const program = ts.createProgram([virtualPath], options, host)
  const diagnostics = ts.getPreEmitDiagnostics(program)
  const formatted = ts.formatDiagnostics(diagnostics, {
    getCanonicalFileName: name => name, getCurrentDirectory: () => process.cwd(), getNewLine: () => '\n'
  })
  return { diagnostics, formatted, source }
}

test('loadCapacity current API call accepts the real Vue reactive nullable form under strict type checking', () => {
  const result = checkContract()
  assert.equal(result.diagnostics.length, 0, result.formatted)
})

test('semantic negative control: the current planItems API still rejects explicit null with TS2345', () => {
  const result = checkContract(true)
  assert.deepEqual(result.diagnostics.map(diagnostic => diagnostic.code), [2345], result.formatted)
})
