import { createHash, randomUUID } from 'node:crypto'
import { execFile } from 'node:child_process'
import { chmod, mkdir, readFile, readdir, rename, rm, stat, writeFile } from 'node:fs/promises'
import { hostname } from 'node:os'
import { dirname, isAbsolute, relative, resolve } from 'node:path'
import { promisify } from 'node:util'

import { SENSITIVE_KEY } from './constants.mjs'

const execFileAsync = promisify(execFile)

export async function renameWithTransientRetry(source, target, {
  renameFile = rename,
  wait = (milliseconds) => new Promise((resolveWait) => setTimeout(resolveWait, milliseconds)),
  maxAttempts = 5
} = {}) {
  for (let attempt = 1; attempt <= maxAttempts; attempt += 1) {
    try {
      await renameFile(source, target)
      return
    } catch (error) {
      if (!['EPERM', 'EBUSY'].includes(error.code) || attempt === maxAttempts) throw error
      await wait(25 * attempt)
    }
  }
}

async function securePrivateTree(path) {
  if (process.platform !== 'win32') {
    const metadata = await stat(path)
    const expectedMode = metadata.isDirectory() ? 0o700 : 0o600
    await chmod(path, expectedMode)
    const persisted = await stat(path)
    if (persisted.isDirectory() !== metadata.isDirectory()
        || (persisted.mode & 0o777) !== expectedMode) {
      throw new Error(`private artifact permission verification failed: ${path}`)
    }
    if (metadata.isDirectory()) {
      const children = await readdir(path)
      await Promise.all(children.map((name) => securePrivateTree(resolve(path, name))))
    }
    return
  }
  const script = [
    "$ErrorActionPreference = 'Stop'",
    '$root = $env:O13_PRIVATE_PATH',
    '$current = [System.Security.Principal.WindowsIdentity]::GetCurrent().User',
    '$paths = @($root)',
    "if ([System.IO.Directory]::Exists($root)) { $paths += @([System.IO.Directory]::EnumerateFileSystemEntries($root, '*', [System.IO.SearchOption]::AllDirectories)) }",
    'foreach ($path in $paths) {',
    '  if ([System.IO.Directory]::Exists($path)) {',
    '    $item = [System.IO.DirectoryInfo]::new($path)',
    '    $security = [System.IO.FileSystemAclExtensions]::GetAccessControl($item)',
    '    $security.SetSecurityDescriptorSddlForm("D:P(A;OICI;FA;;;$($current.Value))", [System.Security.AccessControl.AccessControlSections]::Access)',
    '    [System.IO.FileSystemAclExtensions]::SetAccessControl($item, $security)',
    '    $persisted = [System.IO.FileSystemAclExtensions]::GetAccessControl($item)',
    '  } else {',
    '    $item = [System.IO.FileInfo]::new($path)',
    '    $security = [System.IO.FileSystemAclExtensions]::GetAccessControl($item)',
    '    $security.SetSecurityDescriptorSddlForm("D:P(A;;FA;;;$($current.Value))", [System.Security.AccessControl.AccessControlSections]::Access)',
    '    [System.IO.FileSystemAclExtensions]::SetAccessControl($item, $security)',
    '    $persisted = [System.IO.FileSystemAclExtensions]::GetAccessControl($item)',
    '  }',
    '  $rules = @($persisted.GetAccessRules($true, $true, [System.Security.Principal.SecurityIdentifier]))',
    "  $allow = @($rules | Where-Object AccessControlType -eq 'Allow')",
    '  if (-not $persisted.AreAccessRulesProtected -or $rules.Count -ne 1 -or $allow.Count -ne 1 -or $allow[0].IsInherited -or $allow[0].IdentityReference.Value -ne $current.Value -or (($allow[0].FileSystemRights -band [System.Security.AccessControl.FileSystemRights]::FullControl) -ne [System.Security.AccessControl.FileSystemRights]::FullControl)) {',
    "    throw \"private artifact ACL verification failed: $path\"",
    '  }',
    '}'
  ].join('; ')
  await execFileAsync('pwsh.exe', ['-NoProfile', '-NonInteractive', '-Command', script], {
    env: { ...process.env, O13_PRIVATE_PATH: path }
  })
}

function isInside(parent, candidate) {
  const rel = relative(parent, candidate)
  return rel === '' || (!rel.startsWith('..') && !isAbsolute(rel))
}

function redact(value) {
  if (Array.isArray(value)) return value.map(redact)
  if (!value || typeof value !== 'object') return value
  return Object.fromEntries(Object.entries(value)
    .filter(([key]) => !SENSITIVE_KEY.test(key))
    .map(([key, child]) => [key, redact(child)]))
}

function digestPublicationPayloads(payloads) {
  const publicPayloads = Object.values(payloads).map((payload) =>
    `${JSON.stringify(redact(JSON.parse(payload)), null, 2)}\n`)
  return createHash('sha256').update(publicPayloads.join('\u0000')).digest('hex')
}

export class ExternalRunStore {
  constructor({ rootDir, workspaceRoot, runId, lockStaleMs = 30000,
    now = Date.now, isProcessAlive } = {}) {
    this.rootDir = resolve(rootDir)
    this.workspaceRoot = resolve(workspaceRoot)
    if (isInside(this.workspaceRoot, this.rootDir)) {
      throw new Error('provisioning state directory must be outside the repository')
    }
    if (!/^trial-[a-z0-9]{8,32}$/.test(runId || '')) {
      throw new Error('invalid runId for provisioning store')
    }
    this.runDir = resolve(this.rootDir, runId)
    if (!isInside(this.rootDir, this.runDir)) throw new Error('invalid provisioning run path')
    if (!Number.isSafeInteger(lockStaleMs) || lockStaleMs <= 0) {
      throw new Error('provisioning lockStaleMs must be a positive safe integer')
    }
    this.runId = runId
    this.lockStaleMs = lockStaleMs
    this.now = now
    this.isProcessAlive = isProcessAlive || ((pid) => {
      try {
        process.kill(pid, 0)
        return true
      } catch (error) {
        if (error.code === 'ESRCH') return false
        if (error.code === 'EPERM') return true
        throw error
      }
    })
    this.locksDir = resolve(this.rootDir, '.locks')
    this.lockDir = resolve(this.locksDir, `${runId}.lock`)
    this.reclaimDir = resolve(this.locksDir, `${runId}.reclaim`)
  }

  async #exists(path) {
    try {
      await stat(path)
      return true
    } catch (error) {
      if (error.code === 'ENOENT') return false
      throw error
    }
  }

  async #candidate(kind, owner) {
    await mkdir(this.locksDir, { recursive: true })
    const candidate = resolve(this.locksDir,
      `.${this.runId}.${kind}.${owner.token}.tmp`)
    await mkdir(candidate, { mode: 0o700 })
    await writeFile(resolve(candidate, 'owner.json'), `${JSON.stringify(owner)}\n`, {
      encoding: 'utf8', mode: 0o600
    })
    return candidate
  }

  async #readOwner(directory, label) {
    try {
      const owner = JSON.parse(await readFile(resolve(directory, 'owner.json'), 'utf8'))
      if (owner?.version !== 1 || typeof owner.token !== 'string'
          || !Number.isSafeInteger(owner.pid) || owner.pid <= 0
          || typeof owner.hostname !== 'string'
          || !Number.isSafeInteger(owner.acquiredAt)) {
        throw new Error('invalid lock owner metadata')
      }
      return owner
    } catch (error) {
      if (error.code === 'ENOENT') return null
      throw new Error(`cannot inspect provisioning ${label}: ${error.message}`, { cause: error })
    }
  }

  #sameOwner(first, second) {
    return first && second && first.token === second.token && first.pid === second.pid
      && first.hostname === second.hostname && first.acquiredAt === second.acquiredAt
  }

  async #isProvenStale(owner) {
    if (owner.hostname !== hostname() || this.now() - owner.acquiredAt < this.lockStaleMs) {
      return false
    }
    try {
      return await this.isProcessAlive(owner.pid) === false
    } catch {
      return false
    }
  }

  async #removeOwnedDirectory(directory, owner) {
    const current = await this.#readOwner(directory, 'reclaim guard')
    if (!current) return false
    if (!this.#sameOwner(current, owner)) {
      throw new Error('provisioning reclaim guard ownership changed')
    }
    await rm(directory, { recursive: true })
    return true
  }

  async #recoverOrphanReclaim() {
    const observed = await this.#readOwner(this.reclaimDir, 'reclaim guard')
    if (!observed || !await this.#isProvenStale(observed)) return false
    const quarantine = resolve(this.locksDir,
      `.${this.runId}.reclaim-recovery.${randomUUID()}.tmp`)
    try {
      await rename(this.reclaimDir, quarantine)
    } catch (error) {
      if (error.code === 'ENOENT' || this.#isLockConflict(error)) return false
      throw error
    }
    const moved = await this.#readOwner(quarantine, 'reclaim recovery')
    if (!this.#sameOwner(moved, observed)) {
      if (!await this.#exists(this.reclaimDir)) {
        await rename(quarantine, this.reclaimDir)
      }
      return false
    }
    await rm(quarantine, { recursive: true })
    return true
  }

  #isLockConflict(error) {
    return ['EEXIST', 'EPERM', 'ENOTEMPTY'].includes(error.code)
  }

  async #publish(candidate, target) {
    try {
      await rename(candidate, target)
      return true
    } catch (error) {
      if (!this.#isLockConflict(error)) throw error
      return false
    }
  }

  async #reclaimStaleLock(candidate, observedOwner) {
    if (!await this.#isProvenStale(observedOwner)) return false

    const guardOwner = { version: 1, token: randomUUID(), pid: process.pid,
      hostname: hostname(), acquiredAt: this.now() }
    const guardCandidate = await this.#candidate('reclaim', guardOwner)
    if (!await this.#publish(guardCandidate, this.reclaimDir)) {
      await rm(guardCandidate, { recursive: true, force: true })
      return false
    }
    try {
      const guard = await this.#readOwner(this.reclaimDir, 'reclaim guard')
      if (!this.#sameOwner(guard, guardOwner)) return false
      const currentOwner = await this.#readOwner(this.lockDir, 'run lock')
      if (!this.#sameOwner(currentOwner, observedOwner)) {
        return false
      }
      await rm(this.lockDir, { recursive: true, force: true })
      return await this.#publish(candidate, this.lockDir)
    } finally {
      await this.#removeOwnedDirectory(this.reclaimDir, guardOwner)
    }
  }

  async acquireRunLock() {
    const owner = { version: 1, token: randomUUID(), pid: process.pid,
      hostname: hostname(), acquiredAt: this.now() }
    const candidate = await this.#candidate('lock', owner)
    try {
      if (await this.#exists(this.reclaimDir)) {
        const recovered = await this.#recoverOrphanReclaim()
        if (!recovered || await this.#exists(this.reclaimDir)) {
          throw new Error(`provisioning reclaim guard is active for ${this.runId}`)
        }
      }
      let acquired = await this.#publish(candidate, this.lockDir)
      if (!acquired) {
        const observedOwner = await this.#readOwner(this.lockDir, 'run lock')
        if (observedOwner) acquired = await this.#reclaimStaleLock(candidate, observedOwner)
      }
      if (!acquired) {
        throw new Error(`provisioning run lock is already active for ${this.runId}`)
      }
    } catch (error) {
      await rm(candidate, { recursive: true, force: true })
      throw error
    }

    let released = false
    return async () => {
      if (released) return
      const currentOwner = await this.#readOwner(this.lockDir, 'run lock')
      if (!currentOwner || currentOwner.token !== owner.token) {
        throw new Error('provisioning run lock ownership changed before release')
      }
      await rm(this.lockDir, { recursive: true })
      released = true
    }
  }

  async withRunLock(callback) {
    const release = await this.acquireRunLock()
    try {
      return await callback()
    } finally {
      await release()
    }
  }

  async #write(name, value, { privateFile = false } = {}) {
    await mkdir(this.runDir, { recursive: true })
    const target = resolve(this.runDir, name)
    const temporary = `${target}.${process.pid}.tmp`
    await writeFile(temporary, `${JSON.stringify(redact(value), null, 2)}\n`, {
      encoding: 'utf8', mode: 0o600
    })
    if (privateFile) await securePrivateTree(temporary)
    await renameWithTransientRetry(temporary, target)
    if (privateFile) await securePrivateTree(target)
  }

  async #read(name) {
    try {
      return JSON.parse(await readFile(resolve(this.runDir, name), 'utf8'))
    } catch (error) {
      if (error.code === 'ENOENT') return null
      throw new Error(`cannot read provisioning ${name}: ${error.message}`, { cause: error })
    }
  }

  saveCheckpoint(value) {
    return this.#write('checkpoint.json', value)
  }

  loadCheckpoint() {
    return this.#read('checkpoint.json')
  }

  saveManifest(value) {
    return this.#write('manifest.json', value)
  }

  loadManifest() {
    return this.#read('manifest.json')
  }

  async #verifyArtifactPublication(directory, expectedPayloads, expectedDigest) {
    const fileNames = Object.keys(expectedPayloads)
    const entries = await readdir(directory, { withFileTypes: true })
    const actualNames = entries.map((entry) => entry.name).sort()
    const expectedNames = [...fileNames].sort()
    if (entries.some((entry) => !entry.isFile())
        || JSON.stringify(actualNames) !== JSON.stringify(expectedNames)) {
      throw new Error('k6 artifact publication file set mismatch')
    }
    const payloads = Object.fromEntries(await Promise.all(fileNames.map(async (name) =>
      [name, await readFile(resolve(directory, name), 'utf8')])))
    const actualDigest = digestPublicationPayloads(payloads)
    if (actualDigest !== expectedDigest) {
      throw new Error('k6 artifact publication digest mismatch')
    }
    if (fileNames.some((name) => payloads[name] !== expectedPayloads[name])) {
      throw new Error('k6 artifact publication content mismatch')
    }
  }

  async publishK6Artifacts({ accounts, controls, fixtures }) {
    if (!Array.isArray(accounts) || !Array.isArray(controls) || !fixtures) {
      throw new Error('complete k6 artifacts are required')
    }
    const payloads = {
      'accounts.json': `${JSON.stringify(accounts, null, 2)}\n`,
      'controls.json': `${JSON.stringify(controls, null, 2)}\n`,
      'fixtures.json': `${JSON.stringify(fixtures, null, 2)}\n`
    }
    const digest = digestPublicationPayloads(payloads)
    const publicationId = digest.slice(0, 20)
    const artifactRoot = resolve(this.runDir, 'artifacts')
    const targetDir = resolve(artifactRoot, publicationId)
    const stagingDir = resolve(artifactRoot, `.${publicationId}.${process.pid}.tmp`)
    await mkdir(artifactRoot, { recursive: true })
    await securePrivateTree(artifactRoot)
    await rm(stagingDir, { recursive: true, force: true })
    await mkdir(stagingDir, { mode: 0o700 })
    try {
      await securePrivateTree(stagingDir)
      await Promise.all(Object.entries(payloads).map(([name, payload]) =>
        writeFile(resolve(stagingDir, name), payload, { encoding: 'utf8', mode: 0o600 })))
      await securePrivateTree(stagingDir)
      try {
        await rename(stagingDir, targetDir)
      } catch (error) {
        if (!this.#isLockConflict(error)) throw error
        await rm(stagingDir, { recursive: true, force: true })
      }
      await securePrivateTree(targetDir)
      await this.#verifyArtifactPublication(targetDir, payloads, digest)
    } catch (error) {
      await rm(stagingDir, { recursive: true, force: true })
      throw new Error(`cannot publish k6 artifact set: ${error.message}`, { cause: error })
    }
    const files = Object.keys(payloads)
      .map((name) => `artifacts/${publicationId}/${name}`)
    await this.#write('artifacts-current.json', {
      version: 1, runId: fixtures.runId, digest, publicationId, files
    }, { privateFile: true })
    return { runDir: this.runDir, digest, publicationId, files }
  }
}

export { redact as redactProvisioningData }
