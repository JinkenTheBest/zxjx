function scalarId(value, label, { allowZero = false } = {}) {
  if (!['string', 'number'].includes(typeof value) || String(value).trim() === '') {
    throw new Error(`${label} must be a scalar id`)
  }
  const numeric = Number(value)
  if (!Number.isSafeInteger(numeric) || numeric < (allowZero ? 0 : 1)) {
    throw new Error(`${label} is invalid`)
  }
  return value
}

export function resolveMenuAncestorClosure(rows, directMenuIds, label = 'menu closure') {
  if (!Array.isArray(rows)) throw new Error(`${label} source must be an array`)
  if (!Array.isArray(directMenuIds)) {
    throw new Error(`${label} expected menu ids must be an array`)
  }
  const rowsById = new Map()
  for (const row of rows) {
    if (!row || typeof row !== 'object' || Array.isArray(row)) {
      throw new Error(`${label} source row must be an object`)
    }
    const id = scalarId(row.id, `${label} source row id`)
    const parentId = scalarId(row.parentId, `${label} source row parentId`, { allowZero: true })
    const idKey = String(id)
    if (rowsById.has(idKey)) throw new Error(`${label} source contains duplicate id ${idKey}`)
    rowsById.set(idKey, { id, parentId })
  }
  const directKeys = directMenuIds.map((id) =>
    String(scalarId(id, `${label} expected menu id`)))
  if (new Set(directKeys).size !== directKeys.length) {
    throw new Error(`${label} expected menu ids contain duplicates`)
  }
  const selected = new Map()
  for (const directKey of directKeys) {
    let current = rowsById.get(directKey)
    if (!current) {
      throw new Error(`${label} menu id ${directKey} is outside the target tenant package`)
    }
    const visited = new Set()
    while (current) {
      const currentKey = String(current.id)
      if (visited.has(currentKey)) throw new Error(`${label} menu parent cycle at ${currentKey}`)
      visited.add(currentKey)
      selected.set(currentKey, current.id)
      if (String(current.parentId) === '0') break
      const parentKey = String(current.parentId)
      current = rowsById.get(parentKey)
      if (!current) {
        throw new Error(`${label} menu ancestor ${parentKey} is outside the target tenant package`)
      }
    }
  }
  return [...selected.values()].sort((left, right) =>
    String(left).localeCompare(String(right)))
}
