import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const roleMatrixPath = new URL('../../../docs/trial-run/role-matrix.md', import.meta.url)

test('role matrix requires all seven permission canary restores', async () => {
  const roleMatrix = await readFile(roleMatrixPath, 'utf8')

  assert.match(roleMatrix, /all seven restores/i)
  assert.doesNotMatch(roleMatrix, /all six restores/i)
})
