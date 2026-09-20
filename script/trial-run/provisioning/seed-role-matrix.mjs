import { readFileSync } from 'node:fs'

const PROJECT_ROLE_CODES = Object.freeze([
  'project_leader',
  'project_prod_admin',
  'project_dispatcher',
  'project_workshop_manager',
  'project_workshop_stat',
  'project_worker',
  'project_purchase',
  'project_finance'
])

const ROLE_CODE_SET = new Set(PROJECT_ROLE_CODES)

function sorted(values) {
  return [...new Set(values)].sort((left, right) => String(left).localeCompare(String(right)))
}

function roleMenuStatements(seedSql) {
  return seedSql.split(/;\s*(?:\r?\n|$)/).filter((statement) =>
    /INSERT\s+INTO\s+`?system_role_menu`?/i.test(statement))
}

export function parseSeedMenuCatalog(seedSql) {
  if (typeof seedSql !== 'string' || seedSql.trim() === '') {
    throw new Error('db/seed.sql content is required')
  }
  const catalog = new Map()
  const add = (idText, permission, parentIdText, typeText) => {
    const id = Number(idText)
    const parentId = Number(parentIdText)
    const type = Number(typeText)
    if (!Number.isSafeInteger(id) || id <= 0 || !Number.isSafeInteger(parentId)
        || parentId < 0 || !Number.isSafeInteger(type) || type <= 0) return
    const entry = { id, permission, parentId, type }
    const existing = catalog.get(id)
    if (existing && JSON.stringify(existing) !== JSON.stringify(entry)) {
      throw new Error(`db/seed.sql menu ${id} has conflicting definitions`)
    }
    catalog.set(id, entry)
  }
  const tuplePattern = /\(\s*(\d+)\s*,\s*'[^']*'\s*,\s*'([^']*)'\s*,\s*(\d+)\s*,\s*\d+\s*,\s*(\d+)\s*,/g
  const selectPattern = /(?:SELECT|UNION\s+ALL\s+SELECT)\s+(\d+)(?:\s+AS\s+`?id`?)?\s*,\s*'[^']*'(?:\s+AS\s+`?name`?)?\s*,\s*'([^']*)'(?:\s+AS\s+`?permission`?)?\s*,\s*(\d+)(?:\s+AS\s+`?type`?)?\s*,\s*\d+(?:\s+AS\s+`?sort`?)?\s*,\s*(\d+)/gi
  for (const statement of seedSql.split(/;\s*(?:\r?\n|$)/)) {
    if (!/INSERT\s+INTO\s+`?system_menu`?/i.test(statement)) continue
    for (const match of statement.matchAll(tuplePattern)) {
      add(match[1], match[2], match[4], match[3])
    }
    for (const match of statement.matchAll(selectPattern)) {
      add(match[1], match[2], match[4], match[3])
    }
  }
  return Object.fromEntries([...catalog.entries()].sort(([left], [right]) => left - right))
}

export function parseSeedRoleMatrix(seedSql) {
  if (typeof seedSql !== 'string' || seedSql.trim() === '') {
    throw new Error('db/seed.sql content is required')
  }
  const roleSection = seedSql.match(/-- Project business roles[\s\S]*?-- Root project menu/i)?.[0]
  if (!roleSection) throw new Error('db/seed.sql project role definition section is missing')

  const matrix = Object.fromEntries(PROJECT_ROLE_CODES.map((roleCode) => [roleCode, {
    dataScope: undefined, dataScopeDeptIds: [], permissionCodes: [], permissionMenuIds: []
  }]))
  const definitionPattern = /(?:SELECT|UNION\s+ALL\s+SELECT)\s+'(project_[a-z_]+)'(?:\s+AS\s+`?role_code`?)?\s*,\s*(\d+)/gi
  for (const match of roleSection.matchAll(definitionPattern)) {
    if (!ROLE_CODE_SET.has(match[1])) continue
    const dataScope = Number(match[2])
    const current = matrix[match[1]].dataScope
    if (current !== undefined && current !== dataScope) {
      throw new Error(`db/seed.sql role ${match[1]} has conflicting data scopes`)
    }
    matrix[match[1]].dataScope = dataScope
  }

  const permissionPattern = /(?:SELECT|UNION\s+ALL\s+SELECT)\s+'(project_[a-z_]+)'(?:\s+AS\s+`?role_code`?)?\s*,\s*'(project:[^']+)'/gi
  for (const statement of roleMenuStatements(seedSql)) {
    for (const match of statement.matchAll(permissionPattern)) {
      if (ROLE_CODE_SET.has(match[1])) matrix[match[1]].permissionCodes.push(match[2])
    }
  }

  const menuIdsByPermission = new Map()
  for (const menu of Object.values(parseSeedMenuCatalog(seedSql))) {
    if (!menu.permission) continue
    const existing = menuIdsByPermission.get(menu.permission)
    if (existing !== undefined && existing !== menu.id) {
      throw new Error(`db/seed.sql permission ${menu.permission} maps to multiple menu ids`)
    }
    menuIdsByPermission.set(menu.permission, menu.id)
  }
  for (const [roleCode, value] of Object.entries(matrix)) {
    if (!Number.isSafeInteger(value.dataScope)) {
      throw new Error(`db/seed.sql role ${roleCode} data scope is missing`)
    }
    value.permissionCodes = sorted(value.permissionCodes)
    if (value.permissionCodes.length === 0) {
      throw new Error(`db/seed.sql role ${roleCode} permission matrix is empty`)
    }
    value.permissionMenuIds = value.permissionCodes.map((permission) => {
      const menuId = menuIdsByPermission.get(permission)
      if (menuId === undefined) {
        throw new Error(`db/seed.sql role ${roleCode} permission ${permission} has no menu id`)
      }
      return menuId
    })
  }
  return matrix
}

export function loadSeedRoleMatrix() {
  const seedSql = readFileSync(new URL('../../../db/seed.sql', import.meta.url), 'utf8')
  return parseSeedRoleMatrix(seedSql)
}
