export const COMPLEX_VALUE_LABEL = '复杂内容（已保留）'

export interface CustomFieldRow {
  id: string
  name: string
  valueText: string
  complex: boolean
  valueTouched: boolean
  originalValue: unknown
}

export interface CustomFieldsBuildResult {
  value?: Record<string, unknown>
  errors: Record<string, string>
}

let rowSequence = 0

const nextRowId = () => `custom-field-${++rowSequence}`

const isSimpleValue = (value: unknown) =>
  value == null || ['string', 'number', 'boolean'].includes(typeof value)

const toSimpleText = (value: unknown) => (value == null ? '' : String(value))

export const createEmptyCustomFieldRow = (): CustomFieldRow => ({
  id: nextRowId(),
  name: '',
  valueText: '',
  complex: false,
  valueTouched: true,
  originalValue: undefined
})

export const createCustomFieldRows = (
  value: Record<string, unknown> = {}
): CustomFieldRow[] =>
  Object.entries(value).map(([name, originalValue]) => {
    const complex = !isSimpleValue(originalValue)
    return {
      id: nextRowId(),
      name,
      valueText: complex ? COMPLEX_VALUE_LABEL : toSimpleText(originalValue),
      complex,
      valueTouched: false,
      originalValue
    }
  })

export const buildCustomFieldsValue = (rows: CustomFieldRow[]): CustomFieldsBuildResult => {
  const errors: Record<string, string> = {}
  const normalizedNames = rows.map((row) => row.name.trim())
  const nameCounts = normalizedNames.reduce<Map<string, number>>((counts, name) => {
    if (name) counts.set(name, (counts.get(name) || 0) + 1)
    return counts
  }, new Map())

  rows.forEach((row, index) => {
    const name = normalizedNames[index]
    if (!name) {
      errors[row.id] = '请输入字段名称'
    } else if ((nameCounts.get(name) || 0) > 1) {
      errors[row.id] = '字段名称不能重复'
    }
  })

  if (Object.keys(errors).length) return { errors }

  const value = rows.reduce<Record<string, unknown>>((result, row, index) => {
    result[normalizedNames[index]] = row.valueTouched ? row.valueText : row.originalValue
    return result
  }, {})
  return { value, errors }
}

export const isSameCustomFieldsValue = (
  first: Record<string, unknown>,
  second: Record<string, unknown>
) => {
  const firstKeys = Object.keys(first)
  const secondKeys = Object.keys(second)
  return (
    firstKeys.length === secondKeys.length &&
    firstKeys.every(
      (key) => Object.prototype.hasOwnProperty.call(second, key) && Object.is(first[key], second[key])
    )
  )
}
