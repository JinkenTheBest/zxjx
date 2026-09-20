export declare const SECTION_ORDER: readonly [
  'project-summary',
  'cost-risk',
  'inventory-warning',
  'expense-anomaly',
  'management-advice'
]
export declare const normalizeRunId: (value: string | number | null | undefined) => string
export declare const isStaleResponse: (responseToken: string | number, currentToken: string | number) => boolean
export declare const normalizeDashboard: (payload: any) => any
export declare const formatRuleVersions: (value: Record<string, string> | string | undefined) => string
