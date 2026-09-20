import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'

import {
  resolveTrialLoadProfile,
  resolveTrialThresholds
} from '../lib/trial-contract.js'

test('defines the approved normal and peak load ladder without weakening peak gates', () => {
  assert.deepEqual(resolveTrialLoadProfile('normal-10'), {
    name: 'normal-10', targetVus: 10, duration: '10m', canaryVus: 7
  })
  assert.deepEqual(resolveTrialLoadProfile('peak-20'), {
    name: 'peak-20', targetVus: 20, duration: '2m', canaryVus: 7
  })
  assert.deepEqual(resolveTrialLoadProfile('peak-50'), {
    name: 'peak-50', targetVus: 50, duration: '5m', canaryVus: 7
  })
  assert.deepEqual(resolveTrialLoadProfile('peak-100'), {
    name: 'peak-100', targetVus: 100, duration: '10m', canaryVus: 7
  })
})

test('rejects unknown profiles and manual values that diverge from the approved ladder', () => {
  assert.throws(() => resolveTrialLoadProfile('custom'), /unsupported.*profile/i)
  assert.throws(() => resolveTrialLoadProfile('peak-20', {
    targetVus: '19'
  }), /TRIAL_TARGET_VUS.*peak-20/i)
  assert.throws(() => resolveTrialLoadProfile('peak-50', {
    duration: '4m'
  }), /TRIAL_DURATION.*peak-50/i)
  assert.deepEqual(resolveTrialLoadProfile('', {
    targetVus: '10', duration: '10m'
  }), resolveTrialLoadProfile('normal-10'))
})

test('uses the same or stricter service gates for normal and peak profiles', () => {
  assert.deepEqual(resolveTrialThresholds('main'), {
    minCheckRate: 0.99,
    maxHttpFailureRate: 0.01,
    maxBusinessFailureRate: 0.01,
    p95Ms: 1500,
    p99Ms: 3000
  })
  assert.deepEqual(resolveTrialThresholds('read-heavy'), {
    minCheckRate: 0.995,
    maxHttpFailureRate: 0.005,
    maxBusinessFailureRate: 0.005,
    p95Ms: 1000,
    p99Ms: 2000
  })
  assert.equal(resolveTrialThresholds('main', { p95Ms: '1200' }).p95Ms, 1200)
  assert.equal(resolveTrialThresholds('main', { minCheckRate: '0.999' }).minCheckRate, 0.999)
  assert.deepEqual(resolveTrialThresholds('main', {
    minCheckRate: '1',
    maxHttpFailureRate: '0',
    maxBusinessFailureRate: '0'
  }), {
    minCheckRate: 1,
    maxHttpFailureRate: 0,
    maxBusinessFailureRate: 0,
    p95Ms: 1500,
    p99Ms: 3000
  })

  assert.throws(() => resolveTrialThresholds('main', {
    minCheckRate: '0.98'
  }), /minCheckRate.*weaken/i)
  assert.throws(() => resolveTrialThresholds('main', {
    maxHttpFailureRate: '0.02'
  }), /maxHttpFailureRate.*weaken/i)
  assert.throws(() => resolveTrialThresholds('read-heavy', {
    p99Ms: '2500'
  }), /p99Ms.*weaken/i)
})

test('both k6 entrypoints resolve profiles and guarded thresholds', () => {
  for (const file of ['k6-main-flow.js', 'k6-read-heavy.js']) {
    const source = readFileSync(new URL(`../${file}`, import.meta.url), 'utf8')
    assert.match(source, /resolveTrialLoadProfile/)
    assert.match(source, /resolveTrialThresholds/)
    assert.match(source, /TRIAL_LOAD_PROFILE/)
    assert.match(source, /rate>=\$\{trialThresholds\.minCheckRate\}/)
    assert.match(source, /rate<=\$\{trialThresholds\.maxHttpFailureRate\}/)
    assert.match(source, /rate<=\$\{trialThresholds\.maxBusinessFailureRate\}/)
    assert.match(source, /p\(95\)<=\$\{trialThresholds\.p95Ms\}/)
    assert.match(source, /p\(99\)<=\$\{trialThresholds\.p99Ms\}/)
    assert.doesNotMatch(source, /TRIAL_TARGET_VUS\s*\|\|/)
    assert.doesNotMatch(source, /TRIAL_DURATION\s*\|\|/)
  }
})
