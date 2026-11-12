import assert from 'node:assert/strict'
import { readFileSync, existsSync } from 'node:fs'
import test from 'node:test'
import ts from 'typescript'
const files = ['mobile-uni/src/domain/assignmentLabor.ts','mobile-h5/src/utils/assignmentLabor.ts','yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/assignmentLabor.ts']
for (const file of files) test(`${file}: 金额、实际开始及幂等重试`, () => {
  const url = new URL('../../'+file, import.meta.url)
  assert.ok(existsSync(url), '追加工费领域工具尚未实现')
  const api = {}
  new Function('exports', ts.transpileModule(readFileSync(url,'utf8'), {compilerOptions:{module:ts.ModuleKind.CommonJS}}).outputText)(api)
  assert.equal(api.validateLabor('', '', '2026-10-20'), '')
  for(const value of ['0','0.00','100','9999999999999999.99']) assert.equal(api.validateLabor(value,'2026-10-20','2026-10-20'),'')
  for(const value of ['-1','1.001','1e3','10000000000000000','abc']) assert.match(api.validateLabor(value,'2026-10-20','2026-10-20'),/金额/)
  for(const date of ['2026-10-19','2026-02-30','']) assert.match(api.validateLabor('100',date,'2026-10-20'),/日期/)
  assert.match(api.laborTimingNote(null), /未开始/)
  assert.match(api.laborTimingNote('2026-09-01'), /操作当月/)
  assert.doesNotMatch(api.laborTimingNote('2026-09-01'), /所选月份/)
  let sequence=0
  const retry=api.createLaborSubmission(()=>`request-${++sequence}`)
  const payload={id:'9007199254740993',action:'assign',ownerDeptId:'1',ownerUserId:'2',reason:'增派',additionalLaborAmount:'100',feeDate:'2026-10-20'}
  assert.deepEqual(retry.prepare({...payload,additionalLaborAmount:''}), {})
  const first=retry.prepare(payload)
  assert.equal(first.additionalLaborAmount,'100')
  assert.equal(first.requestId,retry.prepare({...payload}).requestId)
  assert.notEqual(first.requestId,retry.prepare({...payload,reason:'改派'}).requestId)
  assert.notEqual(first.requestId,retry.prepare({...payload,ownerUserId:'3'}).requestId)
  retry.reset()
  assert.notEqual(first.requestId,retry.prepare(payload).requestId)
})
