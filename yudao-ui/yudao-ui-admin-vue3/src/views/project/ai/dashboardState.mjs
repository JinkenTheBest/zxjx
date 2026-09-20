export const SECTION_ORDER = [
  'project-summary',
  'cost-risk',
  'inventory-warning',
  'expense-anomaly',
  'management-advice'
]

const SECTION_TITLES = {
  'project-summary': '项目经营摘要',
  'cost-risk': '成本风险提醒',
  'inventory-warning': '库存预警分析',
  'expense-anomaly': '费用异常提示',
  'management-advice': '管理建议'
}

export const normalizeRunId = (value) => (value === undefined || value === null ? '' : String(value))

export const isStaleResponse = (responseToken, currentToken) => String(responseToken) !== String(currentToken)

export const normalizeDashboard = (payload) => {
  const source = payload?.data ?? payload ?? {}
  const sourceSections = Array.isArray(source.sections) ? source.sections : []
  const byKey = new Map(sourceSections.map((section) => [section.key, section]))
  const status = source.status || 'empty'

  return {
    runId: normalizeRunId(source.runId ?? source.id),
    status,
    generatedAt: source.generatedAt || '',
    scopeLabel: source.scopeLabel || source.scope || '',
    ruleVersions: source.ruleVersions ?? source.ruleVersion ?? '',
    errorMessage: source.errorMessage || '',
    sections: SECTION_ORDER.map((key) => {
      const section = byKey.get(key) || {}
      return {
        ...section,
        key,
        title: section.title || SECTION_TITLES[key],
        status: section.status || status,
        metrics: Array.isArray(section.metrics) ? section.metrics : [],
        findings: Array.isArray(section.findings) ? section.findings : [],
        sourceCount: Number(section.sourceCount || 0)
      }
    })
  }
}

export const formatRuleVersions = (value) => {
  if (!value) return ''
  if (typeof value === 'string') return value
  return Object.entries(value).map(([key, version]) => `${key}: ${version}`).join(' · ')
}
