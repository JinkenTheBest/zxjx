import { readFile } from 'node:fs/promises'
import { setTimeout as delay } from 'node:timers/promises'

const RETRYABLE_STATUS = new Set([429, 502, 503, 504])

function valueAt(source, path) {
  return String(path).split('.').reduce((value, part) => value?.[part], source)
}

function resolveString(value, context, env) {
  const exact = /^\$\{([^}]+)\}$/.exec(value)
  const resolveExpression = (expression) => {
    if (expression.startsWith('secret:')) {
      const name = expression.slice('secret:'.length)
      if (!env[name]) throw new Error(`required runtime secret ${name} is missing`)
      return env[name]
    }
    if (expression.startsWith('secretRef:')) {
      const referencePath = expression.slice('secretRef:'.length)
      const name = valueAt(context, referencePath)
      if (typeof name !== 'string' || !env[name]) {
        throw new Error(`required runtime secret reference ${referencePath} is missing`)
      }
      return env[name]
    }
    if (expression.startsWith('nested:')) {
      const nestedPath = expression.slice('nested:'.length)
      const nested = valueAt(context, nestedPath)
      if (typeof nested !== 'string' || nested.includes('${nested:')) {
        throw new Error(`nested template ${nestedPath} is missing or recursive`)
      }
      return nested.replace(/\$\{([^}]+)\}/g, (match, nestedExpression) => {
        const knownPrefix = ['secret:', 'secretRef:', 'refOr:', 'ref:']
          .some((prefix) => nestedExpression.startsWith(prefix))
        return knownPrefix || valueAt(context, nestedExpression) !== undefined
          ? String(resolveExpression(nestedExpression)) : match
      })
    }
    if (expression.startsWith('refOr:')) {
      const [referencePath, fallbackPath] = expression.slice('refOr:'.length).split(':')
      const key = valueAt(context, referencePath)
      if (key !== undefined && key !== null && String(key).trim() !== '') {
        const result = valueAt(context.resolved?.[key], 'id')
        if (result === undefined || result === null) {
          throw new Error(`recorded server reference ${referencePath} is missing`)
        }
        return result
      }
      const fallback = valueAt(context, fallbackPath)
      if (fallback === undefined || fallback === null) {
        throw new Error(`reference or fallback ${referencePath}:${fallbackPath} is missing`)
      }
      return fallback
    }
    if (expression.startsWith('ref:')) {
      const [itemField, resultField = 'id'] = expression.slice('ref:'.length).split(':')
      const key = valueAt(context.item, itemField)
      const resolved = key === undefined ? undefined : context.resolved?.[key]
      const result = valueAt(resolved, resultField)
      if (result === undefined || result === null) {
        throw new Error(`recorded server reference ${itemField} is missing`)
      }
      return result
    }
    const resolved = valueAt(context, expression)
    if (resolved === undefined || resolved === null) {
      throw new Error(`template value ${expression} is missing`)
    }
    return resolved
  }
  if (exact) return resolveExpression(exact[1])
  return value.replace(/\$\{([^}]+)\}/g, (_match, expression) => String(resolveExpression(expression)))
}

export function resolveTemplate(template, context, env = process.env) {
  if (typeof template === 'string') return resolveString(template, context, env)
  if (Array.isArray(template)) return template.map((value) => resolveTemplate(value, context, env))
  if (template && typeof template === 'object') {
    return Object.fromEntries(Object.entries(template)
      .map(([key, value]) => [key, resolveTemplate(value, context, env)]))
  }
  return template
}

export class ApiError extends Error {
  constructor(kind, message, details = {}) {
    super(message)
    this.name = 'ApiError'
    this.kind = kind
    this.status = details.status
    this.code = details.code
  }
}

export class ApiClient {
  #ownerSessions = new Map()

  constructor({ baseUrl, fetchImpl = globalThis.fetch, token, tenantId, maxAttempts = 3,
    timeoutMs = 15000, env = process.env, ownerLoginOperation = {} }) {
    const parsed = new URL(baseUrl)
    if (!['http:', 'https:'].includes(parsed.protocol) || parsed.username || parsed.password
        || parsed.search || parsed.hash) {
      throw new Error('baseUrl must be a credential-free HTTP(S) URL')
    }
    this.baseUrl = parsed.toString().replace(/\/$/, '')
    this.fetchImpl = fetchImpl
    this.token = token
    this.tenantId = tenantId
    this.maxAttempts = maxAttempts
    this.timeoutMs = timeoutMs
    this.ownerLoginOperation = {
      path: '/system/auth/login', method: 'POST', tokenPath: 'accessToken', ...ownerLoginOperation
    }
    Object.defineProperty(this, 'env', { value: env })
  }

  async #parseResponse(response, method, path, operation = {}) {
    if (!response.ok) {
      throw new ApiError('http', `API ${method} ${path} failed with HTTP ${response.status}`,
        { status: response.status })
    }
    let payload
    try {
      payload = await response.json()
    } catch {
      throw new ApiError('protocol', `API ${method} ${path} returned invalid JSON`)
    }
    if (!payload || typeof payload.code !== 'number') {
      throw new ApiError('protocol', `API ${method} ${path} did not return CommonResult`)
    }
    const accepted = Array.isArray(operation.acceptBusinessCodes)
      && operation.acceptBusinessCodes.includes(payload.code)
    if (payload.code !== 0 && !accepted) {
      throw new ApiError('business', `API ${method} ${path} failed: ${payload.msg || payload.code}`,
        { code: payload.code })
    }
    return operation.returnEnvelope ? payload : payload.data
  }

  async #ownerToken(operation, context) {
    if (operation.auth === 'bootstrap') return this.token
    const actorName = operation.actor || 'owner'
    const actor = context[actorName]
    if (operation.actor && !actor) {
      throw new ApiError('auth', `actor ${actorName} is missing`)
    }
    if (!actor) return this.token
    const tenantId = context.tenantId ?? this.tenantId
    if (tenantId === undefined || tenantId === null) {
      throw new ApiError('auth', `owner ${actor.username || '<unknown>'} tenant is missing`)
    }
    if (typeof actor.username !== 'string' || typeof actor.credentialRef !== 'string') {
      throw new ApiError('auth', 'owner username and credentialRef are required')
    }
    const cacheKey = `${tenantId}:${actor.username}`
    if (this.#ownerSessions.has(cacheKey)) return this.#ownerSessions.get(cacheKey)
    const password = this.env[actor.credentialRef]
    if (!password) throw new Error(`required runtime secret ${actor.credentialRef} is missing`)
    const login = this.ownerLoginOperation
    const url = new URL(this.baseUrl + login.path)
    let response
    try {
      response = await this.fetchImpl(url, {
        method: login.method || 'POST',
        headers: { Accept: 'application/json', 'Content-Type': 'application/json',
          'tenant-id': String(tenantId) },
        body: JSON.stringify({ username: actor.username, password }),
        signal: AbortSignal.timeout(this.timeoutMs)
      })
    } catch (error) {
      if (error instanceof ApiError) throw error
      throw new ApiError('transport', `API POST ${login.path} transport failure`)
    }
    const data = await this.#parseResponse(response, login.method || 'POST', login.path)
    const token = valueAt(data, login.tokenPath || 'accessToken')
    if (typeof token !== 'string' || token.trim() === '') {
      throw new ApiError('protocol', `API POST ${login.path} did not return an access token`)
    }
    this.#ownerSessions.set(cacheKey, token)
    return token
  }

  async #multipartBody(template, context) {
    const form = new FormData()
    for (const [name, valueTemplate] of Object.entries(template.fields || {})) {
      const value = resolveTemplate(valueTemplate, context, this.env)
      if (!['string', 'number', 'boolean'].includes(typeof value)) {
        throw new ApiError('input', `multipart field ${name} must resolve to a scalar`)
      }
      form.append(name, String(value))
    }
    const files = Object.entries(template.files || {})
    if (files.length === 0) throw new ApiError('input', 'multipart request requires a file')
    for (const [name, fileTemplate] of files) {
      const file = resolveTemplate(fileTemplate, context, this.env)
      if (!file || typeof file.path !== 'string' || typeof file.name !== 'string') {
        throw new ApiError('input', `multipart file ${name} requires path and name`)
      }
      let content
      try {
        content = await readFile(file.path)
      } catch {
        throw new ApiError('input', `multipart file ${name} cannot be read`)
      }
      form.append(name, new Blob([content], { type: file.type || 'application/octet-stream' }), file.name)
    }
    return form
  }

  async request(operation, context = {}) {
    const method = operation.method || 'GET'
    const query = resolveTemplate(operation.queryTemplate || {}, context, this.env)
    const url = new URL(this.baseUrl + operation.path)
    for (const [key, value] of Object.entries(query)) {
      if (value !== undefined && value !== null) url.searchParams.set(key, String(value))
    }
    if (operation.bodyTemplate !== undefined && operation.multipartTemplate !== undefined) {
      throw new ApiError('input', 'operation cannot declare both JSON and multipart bodies')
    }
    const body = operation.multipartTemplate !== undefined
      ? await this.#multipartBody(operation.multipartTemplate, context)
      : operation.bodyTemplate === undefined
        ? undefined : resolveTemplate(operation.bodyTemplate, context, this.env)
    const attempts = method === 'GET' ? this.maxAttempts : 1
    let lastError
    for (let attempt = 1; attempt <= attempts; attempt += 1) {
      try {
        const headers = { Accept: 'application/json' }
        if (body !== undefined && !(body instanceof FormData)) headers['Content-Type'] = 'application/json'
        const actor = operation.auth === 'bootstrap'
          ? undefined : context[operation.actor || 'owner']
        const token = await this.#ownerToken(operation, context)
        if (token) headers.Authorization = `Bearer ${token}`
        const targetTenantId = context.tenantId
        if (actor) {
          if (targetTenantId !== undefined) headers['tenant-id'] = String(targetTenantId)
        } else if (this.tenantId !== undefined && this.tenantId !== null) {
          headers['tenant-id'] = String(this.tenantId)
          if (targetTenantId !== undefined && targetTenantId !== null
              && String(targetTenantId) !== String(this.tenantId)) {
            headers['visit-tenant-id'] = String(targetTenantId)
          }
        } else if (targetTenantId !== undefined) {
          headers['tenant-id'] = String(targetTenantId)
        }
        const response = await this.fetchImpl(url, {
          method,
          headers,
          body: body === undefined ? undefined : body instanceof FormData ? body : JSON.stringify(body),
          signal: AbortSignal.timeout(this.timeoutMs)
        })
        if (!response.ok) {
          const error = new ApiError('http', `API ${method} ${operation.path} failed with HTTP ${response.status}`,
            { status: response.status })
          if (attempt < attempts && RETRYABLE_STATUS.has(response.status)) {
            lastError = error
            await delay(100 * attempt)
            continue
          }
          throw error
        }
        return await this.#parseResponse(response, method, operation.path, operation)
      } catch (error) {
        if (error instanceof ApiError) throw error
        lastError = new ApiError('transport', `API ${method} ${operation.path} transport failure`)
        if (attempt >= attempts) throw lastError
        await delay(100 * attempt)
      }
    }
    throw lastError
  }
}
