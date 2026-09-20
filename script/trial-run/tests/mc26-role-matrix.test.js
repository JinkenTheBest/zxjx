import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const roleMatrixPath = new URL('../../../docs/trial-run/role-matrix.md', import.meta.url)

test('cost application fixtures use the approved 40 confirmed and 40 draft distribution', async () => {
  const roleMatrix = await readFile(roleMatrixPath, 'utf8')
  const costApplicationRow = roleMatrix
    .split(/\r?\n/)
    .find((line) => line.startsWith('| cost applications |'))

  assert.ok(costApplicationRow, 'missing cost applications data-volume row')
  assert.match(costApplicationRow, /40 confirmed.*40 draft/i)
  assert.doesNotMatch(costApplicationRow, /processing/i)
  assert.match(costApplicationRow, /rejected and superseded.*isolated operation scenarios/i)
})
