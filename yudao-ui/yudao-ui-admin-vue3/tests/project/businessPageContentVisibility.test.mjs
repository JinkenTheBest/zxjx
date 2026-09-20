import assert from 'node:assert/strict'
import { readdir, readFile } from 'node:fs/promises'
import test from 'node:test'
import { fileURLToPath } from 'node:url'
import path from 'node:path'

const testDir = path.dirname(fileURLToPath(import.meta.url))
const pcRoot = path.resolve(testDir, '../..')

const projectViewsRoot = path.join(pcRoot, 'src/views/project')

const listVueFiles = async (directory) => {
  const entries = await readdir(directory, { withFileTypes: true })
  const files = await Promise.all(entries.map(async (entry) => {
    const resolved = path.join(directory, entry.name)
    return entry.isDirectory() ? listVueFiles(resolved) : entry.name.endsWith('.vue') ? [resolved] : []
  }))
  return files.flat()
}

test('all project business pages render their main content instead of hiding it in native template elements', async () => {
  const pages = await listVueFiles(projectViewsRoot)
  for (const page of pages) {
    const source = await readFile(page, 'utf8')
    const bareTemplates = source.match(/^\s*<template>\s*$/gm) ?? []
    assert.equal(
      bareTemplates.length,
      1,
      `${path.relative(pcRoot, page)} must only contain the SFC root <template>; nested template blocks need a Vue directive`
    )
  }
})

test('handover list keeps review information compact', async () => {
  const source = await readFile(path.join(projectViewsRoot, 'process/handover/index.vue'), 'utf8')
  assert.match(source, /label="审核意见"/)
  assert.match(source, /reviewOpinion\(row\)/)
  assert.doesNotMatch(source, /<ProjectReviewRecordPanel\s+:records="getReviewRecords\(row\)"/)
})

test('plan approval detail keeps trace and logs readable without a squeezed sidebar', async () => {
  const source = await readFile(path.join(projectViewsRoot, 'planApproval/PlanApprovalDetailDialog.vue'), 'utf8')
  assert.match(source, /\.plan-approval-detail__layout\s*\{[^}]*grid-template-columns:\s*minmax\(0,\s*1fr\)/s)
  assert.match(source, /\.plan-approval-detail__side-panel\s*\{[^}]*position:\s*static/s)
  assert.match(source, /\.plan-approval-detail__side-panel\s*\{[^}]*grid-column:\s*1/s)
  assert.match(source, /overflow-wrap:\s*anywhere/)
  assert.doesNotMatch(source, /grid-template-columns:\s*minmax\(0,\s*1fr\)\s+280px/)
})
