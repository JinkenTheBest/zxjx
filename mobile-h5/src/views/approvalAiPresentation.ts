import { formatDisplayNumber } from '@/utils/numberDisplay'
import type { ApprovalAiResult } from '@/api/mobileApply'
import { metricLabels } from './ai/insightPresentation'

const evidenceLabels: Record<string, string> = {
  ...metricLabels, qty: '申请数量', unitPrice: '申请单价', referencePrice: '参考单价',
  referencePriceRate: '申请单价与参考价比值', shortageQty: '短缺数量'
}

function record(value: unknown): Record<string, unknown> {
  return value && typeof value === 'object' && !Array.isArray(value) ? value as Record<string, unknown> : {}
}

function isNumeric(value: unknown): boolean {
  return (typeof value === 'number' && Number.isFinite(value) && value >= 0)
    || (typeof value === 'string' && /^\d+(?:\.\d+)?$/.test(value))
}

export function approvalAiSummary(result: ApprovalAiResult | undefined, applicationType?: string): string {
  if (!result) return '尚未生成分析结果。'
  const summary = result.summary?.trim() || ''
  if (/[\u4e00-\u9fff]/.test(summary) && !/^(Material requisition|Cost application) /i.test(summary)) return summary
  const metrics = { ...record(result.evidenceJson), ...record(result.resultJson?.metrics) }
  if (applicationType === 'material_requisition' && result.modelName === 'rule-engine-v1') {
    const keys = ['itemCount', 'totalAmount', 'shortageItemCount', 'overReferencePriceItemCount']
    const values = keys.map(key => metrics[key])
    if (values.every(isNumeric)) {
      return `已有分析依据：共 ${formatDisplayNumber(values[0])} 项物料，合计 ${formatDisplayNumber(values[1])} 元，库存不足 ${formatDisplayNumber(values[2])} 项，单价达到参考价预警阈值 ${formatDisplayNumber(values[3])} 项。`
    }
  }
  if (applicationType === 'cost_apply' && result.modelName === 'rule-engine-v1') {
    const values = ['applyAmount', 'applyAmountRate', 'projectedCostRate'].map(key => metrics[key])
    if (values.every(isNumeric)) {
      return `已有分析依据：申请金额 ${formatDisplayNumber(values[0])} 元，申请金额与合同金额比值 ${formatDisplayNumber(values[1])}，预计成本与合同金额比值 ${formatDisplayNumber(values[2])}。`
    }
  }
  return summary ? '该历史结果尚无中文摘要，请核对下方业务依据。' : '该结果未提供摘要，请核对下方业务依据。'
}

export function approvalAiEvidenceRows(result: ApprovalAiResult | undefined, statusText: (value?: string) => string) {
  const rows: Array<{ label: string; value: string }> = []
  const evidence = record(result?.evidenceJson)
  const values = { ...record(result?.resultJson?.metrics), ...evidence }
  function append(source: Record<string, unknown>, prefix = '') {
    for (const [key, value] of Object.entries(source)) {
      if (!evidenceLabels[key] || value == null || value === '') continue
      if (typeof value !== 'string' && typeof value !== 'number' && typeof value !== 'boolean') continue
      rows.push({
        label: `${prefix}${evidenceLabels[key]}`,
        value: key === 'approvalStatus' ? statusText(typeof value === 'string' ? value : undefined)
          : typeof value === 'boolean' ? value ? '是' : '否' : formatDisplayNumber(value)
      })
    }
  }
  append(values)
  if (Array.isArray(evidence.items)) {
    evidence.items.forEach((item, index) => append(record(item), `物料 ${index + 1} · `))
  }
  return rows
}
