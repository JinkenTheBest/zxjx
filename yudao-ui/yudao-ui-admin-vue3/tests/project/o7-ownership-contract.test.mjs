import assert from 'node:assert/strict'
import { readFile, readdir } from 'node:fs/promises'
import { dirname, resolve } from 'node:path'
import test from 'node:test'
import { fileURLToPath } from 'node:url'

const repositoryRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../../../..')
const pcRoot = resolve(repositoryRoot, 'yudao-ui/yudao-ui-admin-vue3')
const projectViewsRoot = resolve(pcRoot, 'src/views/project')

const revisedFlowComponents = [
  'project/process/handover/index',
  'project/quality/acceptance/index',
  'project/material/inbound/index',
  'project/contract/index'
]

const alternateComponents = [
  'project/processHandover/index',
  'project/acceptanceRecord/index',
  'project/productInbound/index'
]

test('O7 owns the canonical revised-flow menu components without legacy substitutes', async () => {
  const seed = await readFile(resolve(repositoryRoot, 'db/seed.sql'), 'utf8')

  for (const component of revisedFlowComponents) {
    assert.ok(seed.includes(`'${component}'`), `seed is missing O7 component ${component}`)
  }
  for (const component of alternateComponents) {
    assert.equal(seed.includes(component), false, `seed must not use alternate component ${component}`)
  }
})

test('O7 keeps revised-flow pages in their canonical directories only', async () => {
  for (const component of revisedFlowComponents) {
    const source = await readFile(resolve(pcRoot, `src/views/${component}.vue`), 'utf8')
    assert.ok(source.trim().length > 0, `canonical O7 page is empty: ${component}.vue`)
  }

  const projectDirectories = new Set(
    (await readdir(projectViewsRoot, { withFileTypes: true }))
      .filter((entry) => entry.isDirectory())
      .map((entry) => entry.name)
  )
  for (const component of alternateComponents) {
    const [alternateDirectory] = component.slice('project/'.length).split('/')
    assert.equal(
      projectDirectories.has(alternateDirectory),
      false,
      `O7 must not add alternate page directory src/views/project/${alternateDirectory}`
    )
  }
})
