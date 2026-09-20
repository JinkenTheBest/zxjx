import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'

const read = (file) => readFileSync(new URL(`../../src/${file}`, import.meta.url), 'utf8')

test('shared approval process settings accepts business object metadata', () => {
  const source = read('views/project/shared/ApprovalProcessSettings.vue')
  assert.match(source, /defineProps<\{[\s\S]*objectCode:\s*string[\s\S]*objectName:\s*string/)
  assert.match(source, /getApplicationProcessConfig\(props\.objectCode\)/)
  assert.match(source, /objectCode:\s*props\.objectCode/)
  assert.match(source, /objectName:\s*props\.objectName/)
  assert.doesNotMatch(source, /project_material_requisition/)
})

test('material, cost and plan approval pages expose the same process binding entry', () => {
  const pages = [
    ['materialRequisition/index.vue', 'project_material_requisition', '领料申请'],
    ['costApply/index.vue', 'project_cost_apply', '费用申请'],
    ['planApproval/index.vue', 'project_plan_approval', '计划审批']
  ]
  for (const [page, objectCode, objectName] of pages) {
    const source = read(`views/project/${page}`)
    assert.match(source, /import ApprovalProcessSettings from '@\/views\/project\/shared\/ApprovalProcessSettings\.vue'/)
    assert.ok(source.includes(`object-code="${objectCode}"`), page)
    assert.ok(source.includes(`object-name="${objectName}"`), page)
    assert.match(source, /v-if="canConfigureProcess"/)
    assert.match(source, /project:object-def:create/)
    assert.match(source, /project:object-def:update/)
  }
})
