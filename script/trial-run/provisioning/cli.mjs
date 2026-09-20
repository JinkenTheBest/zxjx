#!/usr/bin/env node
import { createHash } from 'node:crypto'
import { readFile } from 'node:fs/promises'
import { dirname, resolve } from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { isDeepStrictEqual } from 'node:util'

import { ApiClient } from './api-client.mjs'
import { buildK6Artifacts } from './artifacts.mjs'
import { validateProvisioningContract } from './contract.mjs'
import { ProvisioningEngine } from './engine.mjs'
import { buildProvisioningPlan, renderDryRun, selectPlanStages } from './plan.mjs'
import { ExternalRunStore } from './store.mjs'

const APPROVED_ISOLATED_BASE_URL = 'http://127.0.0.1:49080/admin-api'

const VALUE_FLAGS = Object.freeze({
  '--contract': 'contractPath',
  '--state-dir': 'stateDir',
  '--run-id': 'runId',
  '--from-stage': 'fromStage',
  '--through-stage': 'throughStage'
})

export function parseCliArgs(argv) {
  const args = { cleanup: false, dryRun: false }
  for (let index = 0; index < argv.length; index += 1) {
    const argument = argv[index]
    if (argument === '--dry-run') args.dryRun = true
    else if (argument === '--cleanup') args.cleanup = true
    else if (argument in VALUE_FLAGS) {
      const value = argv[index + 1]
      if (!value || value.startsWith('--')) throw new Error(`${argument} requires a value`)
      args[VALUE_FLAGS[argument]] = value
      index += 1
    } else {
      throw new Error(`unknown argument ${argument}`)
    }
  }
  if (args.dryRun && args.cleanup) throw new Error('--dry-run and --cleanup cannot be combined')
  if (args.cleanup && (args.fromStage || args.throughStage)) {
    throw new Error('--cleanup cannot be combined with a stage range')
  }
  return args
}

async function loadContract(contractPath) {
  if (!contractPath) throw new Error('--contract is required')
  try {
    return JSON.parse(await readFile(resolve(contractPath), 'utf8'))
  } catch (error) {
    throw new Error(`cannot load provisioning contract: ${error.message}`, { cause: error })
  }
}

function stableValue(value) {
  if (Array.isArray(value)) return value.map(stableValue)
  if (!value || typeof value !== 'object') return value
  return Object.fromEntries(Object.keys(value).sort()
    .map((key) => [key, stableValue(value[key])]))
}

function persistedStateDigest(record) {
  return createHash('sha256').update(JSON.stringify(stableValue({
    version: 1, runId: record.runId, revision: record.revision,
    previousDigest: record.previousDigest, resources: record.resources
  }))).digest('hex')
}

async function assertPublishableState(fullPlan, resources, store) {
  const [checkpoint, manifest] = await Promise.all([
    store.loadCheckpoint(), store.loadManifest()
  ])
  const persistedResources = JSON.parse(JSON.stringify(resources))
  if (!checkpoint || !manifest || checkpoint.runId !== fullPlan.runId
      || manifest.runId !== fullPlan.runId
      || checkpoint.revision !== manifest.revision
      || checkpoint.previousDigest !== manifest.previousDigest
      || checkpoint.stateDigest !== manifest.stateDigest
      || checkpoint.stateDigest !== persistedStateDigest(checkpoint)
      || manifest.stateDigest !== persistedStateDigest(manifest)
      || !isDeepStrictEqual(checkpoint.resources, manifest.resources)
      || !isDeepStrictEqual(persistedResources, manifest.resources)) {
    throw new Error('k6 artifact publication requires matching persisted checkpoint/manifest evidence')
  }
  if (Object.keys(manifest.cleanup?.completed || {}).length > 0) {
    throw new Error('k6 artifact publication is forbidden after cleanup has started')
  }
  for (const stageName of fullPlan.order) {
    for (const item of fullPlan.stages[stageName].items) {
      const completed = checkpoint.completed?.[`${stageName}:${item.key}`]
      const resource = resources.find((entry) => entry.stage === stageName
        && entry.key === item.key)
      if (!completed || !resource || String(completed.id) !== String(resource.id)) {
        throw new Error(`k6 artifact publication requires completed evidence for ${stageName}:${item.key}`)
      }
    }
  }
}

export async function assertBootstrapIdentity(api, env = process.env) {
  const expected = env.TRIAL_ADMIN_USER_ID
  if (typeof expected !== 'string' || !/^[1-9]\d*$/.test(expected)) {
    throw new Error('TRIAL_ADMIN_USER_ID must be a positive integer')
  }
  const profile = await api.request({
    path: '/system/user/profile/get', method: 'GET', auth: 'bootstrap'
  })
  if (!profile || !['string', 'number'].includes(typeof profile.id)
      || String(profile.id) !== expected) {
    throw new Error('bootstrap token user does not match TRIAL_ADMIN_USER_ID')
  }
}

export async function publishCompletedRun({ fullPlan, selectedPlan, resources, store,
  env = process.env }) {
  const finalStage = fullPlan.order.at(-1)
  if (selectedPlan.order.at(-1) !== finalStage) {
    throw new Error(`final provisioning stage ${finalStage} is required before publishing k6 artifacts`)
  }
  return store.withRunLock(async () => {
    await assertPublishableState(fullPlan, resources, store)
    const artifacts = buildK6Artifacts({ plan: fullPlan, resources, env })
    return store.publishK6Artifacts(artifacts)
  })
}

export async function runCli(argv, options = {}) {
  const args = parseCliArgs(argv)
  if (!args.runId) throw new Error('--run-id is required')
  const env = options.env || process.env
  const stdout = options.stdout || process.stdout
  const workspaceRoot = resolve(options.workspaceRoot ||
    dirname(fileURLToPath(new URL('../../../', import.meta.url))))
  const contract = validateProvisioningContract(await loadContract(args.contractPath))
  if (contract.baseUrl !== APPROVED_ISOLATED_BASE_URL) {
    throw new Error(`provisioning contract must use approved isolated base URL ${APPROVED_ISOLATED_BASE_URL}`)
  }
  if (contract.bootstrapTenantId !== 1) {
    throw new Error('provisioning contract must use approved bootstrap tenant 1')
  }
  const fullPlan = buildProvisioningPlan({ runId: args.runId })
  const plan = selectPlanStages(fullPlan, args)

  if (args.dryRun) {
    const output = renderDryRun(plan)
    stdout.write(`${JSON.stringify(output, null, 2)}\n`)
    return output
  }
  if (!args.stateDir) throw new Error('--state-dir is required outside dry-run mode')
  if (!env.TRIAL_ADMIN_TOKEN) throw new Error('TRIAL_ADMIN_TOKEN is required outside dry-run mode')
  const store = new ExternalRunStore({
    rootDir: args.stateDir, workspaceRoot, runId: args.runId
  })
  const api = new ApiClient({
    baseUrl: contract.baseUrl,
    token: env.TRIAL_ADMIN_TOKEN,
    tenantId: contract.bootstrapTenantId,
    ownerLoginOperation: contract.auth?.ownerLogin,
    fetchImpl: options.fetchImpl || globalThis.fetch,
    env
  })
  await assertBootstrapIdentity(api, env)
  const engine = new ProvisioningEngine({ api, store, contract, plan })
  const result = args.cleanup ? await engine.cleanup() : await engine.run()
  const published = !args.cleanup && plan.order.at(-1) === fullPlan.order.at(-1)
    ? await publishCompletedRun({ fullPlan, selectedPlan: plan,
      resources: result.resources, store, env }) : null
  const output = args.cleanup
    ? { mode: 'cleanup', runId: result.runId, cleaned: result.cleaned }
    : {
        mode: 'provision',
        runId: result.runId,
        resources: result.resources.length,
        stages: plan.order,
        artifacts: published?.files || []
      }
  stdout.write(`${JSON.stringify(output, null, 2)}\n`)
  return output
}

const invokedPath = process.argv[1] ? pathToFileURL(resolve(process.argv[1])).href : ''
if (invokedPath === import.meta.url) {
  runCli(process.argv.slice(2)).catch((error) => {
    process.stderr.write(`provisioning failed: ${error.message}\n`)
    process.exitCode = 1
  })
}
