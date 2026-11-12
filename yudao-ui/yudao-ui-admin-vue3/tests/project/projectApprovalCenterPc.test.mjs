import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'
import { fileURLToPath } from 'node:url'
import path from 'node:path'
import { filterBusinessMenus } from '../../src/store/modules/businessMenu.mjs'

const testDir = path.dirname(fileURLToPath(import.meta.url))
const pcRoot = path.resolve(testDir, '../..')
const projectRoot = path.resolve(pcRoot, '../..')
const readPc = (relativePath) => readFile(path.join(pcRoot, relativePath), 'utf8')

test('PC project approval center uses the project business approval APIs', async () => {
  const api = await readPc('src/api/project/approval/index.ts')
  for (const endpoint of [
    '/project/approval/task/todo-page',
    '/project/approval/task/done-page',
    '/project/approval/task/detail',
    '/project/approval/task/approve',
    '/project/approval/task/reject'
  ]) {
    assert.ok(api.includes(endpoint), `missing endpoint ${endpoint}`)
  }
})

test('PC 我的审批 lists all three business types and opens business detail with approval actions', async () => {
  const page = await readPc('src/views/project/approval/index.vue')
  for (const token of [
    '我的审批',
    'cost_apply',
    'material_requisition',
    'plan_approval',
    'ProjectApplicationApprovalActions',
    'ProjectAttachmentPanel',
    'ProjectApprovalTracePanel',
    'project_cost_apply',
    'project_material_requisition',
    'project_plan_approval'
  ]) {
    assert.ok(page.includes(token), `missing approval page token ${token}`)
  }
})

test('PC 我的审批 loads business fields from each application detail API instead of print templates', async () => {
  const page = await readPc('src/views/project/approval/index.vue')
  for (const token of [
    'ProjectCostApplyApi.getCostApply',
    'ProjectMaterialRequisitionApi.getRequisition',
    'ProjectPlanApprovalApi.getPlan',
    'loadBusinessDetail',
    'businessDetailRows'
  ]) {
    assert.ok(page.includes(token), `missing business detail token ${token}`)
  }
  assert.doesNotMatch(page, /ProjectPrintApi|createPrintPreviewRows|print-template/)
})

test('PC 我的审批通过当前节点后自动刷新同一申请的审批轨迹', async () => {
  const page = await readPc('src/views/project/approval/index.vue')
  assert.match(page, /const approvalTraceRevision = ref\(0\)/)
  assert.match(page, /<ProjectApprovalTracePanel[\s\S]*?:key="approvalTraceRevision"/)
  const completedHandler = page.match(/const handleApprovalCompleted = async \(\) => \{([\s\S]*?)\n\}/)?.[1] || ''
  assert.match(completedHandler, /approvalTraceRevision\.value \+= 1/)
})

test('business application details expose only the shared current-node approve and reject actions', async () => {
  const component = await readPc('src/views/project/shared/ProjectApplicationApprovalActions.vue')
  assert.ok(component.includes("approvalDetail?.todoTask"))
  assert.ok(component.includes('approveApprovalTask'))
  assert.ok(component.includes('rejectApprovalTask'))
  assert.ok(component.includes('通过'))
  assert.ok(component.includes('驳回'))
  assert.doesNotMatch(component, /转办|委派|加签|退回/)

  for (const file of [
    'src/views/project/costApply/index.vue',
    'src/views/project/materialRequisition/index.vue',
    'src/views/project/planApproval/PlanApprovalDetailDialog.vue'
  ]) {
    const source = await readPc(file)
    assert.ok(source.includes('ProjectApplicationApprovalActions'), `${file} must use shared approval actions`)
  }
})

test('project dashboard and menu use 我的审批 instead of the generic BPM todo entry', async () => {
  const dashboard = await readPc('src/views/project/dashboard/index.vue')
  const seed = await readFile(path.join(projectRoot, 'db/seed.sql'), 'utf8')
  assert.ok(dashboard.includes("path: '/project/approval'"))
  assert.ok(seed.includes("(7802, '我的审批', 'project:approval:query'"))
})

test('我的审批 survives the PC business menu filter', () => {
  const routes = [
    {
      id: 7800,
      path: '/project',
      children: [
        {
          id: 7802,
          parentId: 7800,
          path: 'approval',
          name: '我的审批',
          component: 'project/approval/index'
        }
      ]
    }
  ]

  const filtered = filterBusinessMenus(routes, new Set(['project:approval:query']))
  const approvalRoute = filtered
    .flatMap((group) => group.children || [])
    .find((route) => route.component === 'project/approval/index')

  assert.equal(approvalRoute?.name, '我的审批')
  assert.equal(approvalRoute?.component, 'project/approval/index')
  assert.equal(approvalRoute?.path, '/project/approval')
})
