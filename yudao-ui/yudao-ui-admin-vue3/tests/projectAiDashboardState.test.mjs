import assert from 'node:assert/strict'
import { existsSync } from 'node:fs'
import { test } from 'node:test'
import { pathToFileURL } from 'node:url'
import path from 'node:path'

const root = path.resolve(import.meta.dirname, '..')
const stateFile = path.join(root, 'src/views/project/ai/dashboardState.mjs')

test('AI dashboard state module exists and fixes the five-section contract', async () => {
  assert.equal(existsSync(stateFile), true, 'dashboard state module is required')
  const state = await import(pathToFileURL(stateFile).href)

  assert.deepEqual(state.SECTION_ORDER, [
    'project-summary',
    'cost-risk',
    'inventory-warning',
    'expense-anomaly',
    'management-advice'
  ])

  const dashboard = state.normalizeDashboard({
    id: '9007199254740993',
    status: 'success',
    generatedAt: '2026-08-24 09:00:00',
    scopeLabel: '当前数据权限范围',
    ruleVersions: { cost: 'v3' },
    sections: [
      { key: 'cost-risk', title: '成本风险', sourceCount: 2 },
      { key: 'project-summary', title: '项目经营摘要', sourceCount: 1 }
    ]
  })

  assert.equal(dashboard.runId, '9007199254740993')
  assert.deepEqual(dashboard.sections.map((section) => section.key), state.SECTION_ORDER)
  assert.equal(dashboard.sections[0].sourceCount, 1)
  assert.equal(dashboard.sections[1].sourceCount, 2)
})

test('late dashboard responses are rejected after a newer run becomes current', async () => {
  assert.equal(existsSync(stateFile), true, 'dashboard state module is required')
  const state = await import(pathToFileURL(stateFile).href)
  assert.equal(state.isStaleResponse('100', '101'), true)
  assert.equal(state.isStaleResponse('101', '101'), false)
  assert.equal(state.isStaleResponse('100', '100'), false)
})
