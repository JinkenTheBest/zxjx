export type ProjectColumnType =
  | 'text'
  | 'money'
  | 'percent'
  | 'status'
  | 'risk'
  | 'date'
  | 'datetime'
  | 'number'
  | 'json'
  | 'boolean'

export interface ProjectColumnConfig {
  prop: string
  label: string
  type?: ProjectColumnType
  width?: string | number
  minWidth?: string | number
}

export interface ProjectSearchFieldConfig {
  prop: string
  label: string
  placeholder?: string
  type?: 'input' | 'select'
  options?: Array<{ label: string; value: string | number | boolean }>
}

export interface ProjectListPageConfig {
  title: string
  subtitle: string
  icon: string
  endpoint: string
  columns: ProjectColumnConfig[]
  searchFields?: ProjectSearchFieldConfig[]
  readonly?: boolean
  rowHint?: string
}
