import type { AiMetric, AiSectionKey, AiSource } from '@/api/aiDashboard'
import { formatDate, formatNumber } from '@/domain/businessDisplay'
import { businessStatusLabel } from '@/domain/businessLabels'

export const categories: { key: AiSectionKey; title: string }[] = [
  { key: 'project-summary', title: '项目经营摘要' }, { key: 'cost-risk', title: '成本风险提醒' },
  { key: 'inventory-warning', title: '库存预警分析' }, { key: 'expense-anomaly', title: '费用异常提示' }, { key: 'management-advice', title: '管理建议' }
]
const statuses: Record<string, string> = { empty: '暂无结论', pending: '等待分析', running: '分析中', success: '分析完成', partial: '部分完成', failed: '分析失败' }
export const statusLabel = (status?: string) => Object.hasOwn(statuses, status || '') ? statuses[status!] : '状态待核对'
export const statusTone = (status?: string) => status === 'success' ? 'success' : status === 'failed' ? 'danger' : 'neutral'
const riskLabels: Record<string, string> = { high: '高风险', medium: '需关注', low: '低风险', normal: '正常' }
export const riskLabel = (level?: string) => riskLabels[level?.toLowerCase() || ''] || '风险待核对'
const messages: Record<string, string> = { SNAPSHOT_EXECUTION_FAILED: '本次分析执行失败，请在PC端重新分析。', ANALYZER_UNAVAILABLE: '该项分析暂不可用。', ANALYZER_FAILED: '该项分析执行失败，暂未生成有效结论。', AI_MANAGEMENT_SUGGESTION_UNAVAILABLE: '管理建议暂未生成，请在PC端重新分析。', AI_QUOTA_EXHAUSTED: 'AI服务额度不足，管理建议暂不可用。', AI_RESPONSE_INVALID: 'AI返回内容不完整，请重新分析。', AI_CREDENTIAL_MISSING: 'AI服务尚未配置，请联系管理员。' }
export const analysisMessage = (value?: string): string => {
  if (!value) return ''
  if (Object.hasOwn(messages, value)) return messages[value]
  return /[\u4e00-\u9fff]/.test(value) && !/StackTrace|Exception|\bat\s+\w+\.|^snapshot-lifecycle|^AI snapshot sections/i.test(value) ? value : '本次分析内容暂不可读，请在PC端核对分析结果。'
}
const actions: Record<string, string> = { REVIEW_PROGRESS: '复核进度', REVIEW_COST: '复核成本', REVIEW_MATERIAL: '复核物料', REVIEW_INVENTORY: '复核库存', REVIEW_REPORT: '复核报表' }
export const findingTitle = (value?: string) => value && Object.hasOwn(actions, value) ? actions[value] : value && /[\u4e00-\u9fff]/.test(value) ? value : '分析结论'
export const reportLabels: Record<string, string> = { overdue_projects: '逾期项目', project_progress: '项目执行总览', project_status: '项目执行总览', project_rank: '项目执行总览', receipt_trend: '回款趋势', work_hours: '工时统计', profit_rank: '项目利润分析', cost_structure: '成本结构', material: '领料分析', warning_list: '库存预警', expense: '费用分析' }
const metricLabels: Record<string, string> = {
  incompleteProjectCount: '合同金额待补充项目', analyzedProjectCount: '可完整分析项目', visibleMaterialCount: '物料数', analyzableMaterialCount: '可分析物料数', incompleteMaterialCount: '库存数据待补充', totalWarningCount: '预警物料数', highWarningCount: '低于安全库存', mediumWarningCount: '接近安全库存',
  visibleProjectCount: '可见项目数', inProgressProjectCount: '进行中项目数', completedProjectCount: '已完成项目数', overdueProjectCount: '逾期项目数', averageProgressPercent: '平均进度', totalContractAmount: '合同总额', totalReceivedAmount: '累计回款', totalCostAmount: '累计成本', totalProfitAmount: '回款利润', totalWorkHours: '累计工时',
  contractAmount: '合同金额', receivedAmount: '回款金额', profitAmount: '回款利润', profitRate: '回款利润率', averageProfitRate: '平均回款利润率', progressPercent: '进度', progressRate: '进度比例', receivedRate: '回款比例', materialAmount: '材料成本', expenseAmount: '费用金额', otherAmount: '其他成本', laborAmount: '人工成本', laborWorkHours: '人工工时',
  totalCostRate: '成本占比', materialCostRate: '材料成本占比', expenseCostRate: '费用占比', costLedgerCount: '成本流水数', expenseApplicationCount: '费用申请数', totalCostRateMediumThreshold: '成本中风险阈值', totalCostRateHighThreshold: '成本高风险阈值', paymentLagThreshold: '回款滞后阈值',
  safeStock: '安全库存', currentStock: '当前库存', availableStock: '可用库存', safeStockGap: '安全库存缺口', maxStock: '库存上限', maxStockGap: '超储数量', recentDays: '近期天数', recentOutboundCount: '近期出库次数', recentOutboundQty: '近期出库数量', frequentOutboundCountThreshold: '频繁出库阈值', backlogDaysThreshold: '积压天数阈值',
  itemCount: '明细数', totalQty: '总数量', totalAmount: '总金额', shortageItemCount: '短缺明细数', overReferencePriceItemCount: '超参考价明细数', referencePriceRateMediumThreshold: '参考价中风险阈值', reportCode: '报表类型', reportName: '报表名称', rowCount: '记录数', numericMetricCount: '数值指标数', totalMetricValue: '指标合计', maxMetricValue: '最大指标值', maxMetricLabel: '最大指标项',
  currentCostAmount: '当前成本', projectedCostAmount: '预计成本', applyAmount: '申请金额', remainingBudget: '剩余预算', projectedCostRate: '预计成本占比', applyAmountRate: '申请金额占比', applyAmountRateMediumThreshold: '申请金额中风险阈值', applyAmountRateHighThreshold: '申请金额高风险阈值', projectedCostRateHighThreshold: '预计成本高风险阈值',
  amount: '金额', amountRate: '金额占比', sourceCount: '来源数', applyNo: '申请单号', requisitionNo: '领料单号', approvalStatus: '审批状态', status: '项目状态', costType: '费用类型', projectCode: '项目编号', projectName: '项目名称', materialCode: '物料编码', materialName: '物料名称', specModel: '规格型号', unit: '单位',
  planFinishDate: '计划完成日期', bizDate: '业务日期', latestOutboundTime: '最近出库时间', dimension: '统计维度', itemName: '项目名称', metricName: '指标名称', metricValue: '指标值', metricUnit: '指标单位', filename: '文件名', sheetName: '工作表', remark: '备注'
}
export const visibleMetrics = (metrics?: AiMetric[]) => (metrics || []).flatMap(metric => {
  const parts = metric.label.split(' · '), key = parts[parts.length - 1]
  if (/(?:Id|Ids)$/i.test(key)) return []
  const label = Object.hasOwn(metricLabels, key) ? metricLabels[key] : /[\u4e00-\u9fff]/.test(key) ? key : '其他指标'
  let value = formatNumber(metric.value)
  if (['profitRate', 'averageProfitRate', 'progressPercent', 'averageProgressPercent'].includes(key) && value !== '—') value += '%'
  if (key === 'reportCode') value = reportLabels[value.replace(/-/g, '_')] || '业务报表'
  if (key === 'approvalStatus' || key === 'status') value = businessStatusLabel(value)
  if (key === 'costType') value = sourceLabel(value)
  if (key === 'planFinishDate' || key === 'bizDate') value = formatDate(metric.value)
  if (key === 'latestOutboundTime') value = formatDate(metric.value, true)
  const prefix = parts.length > 1 ? reportLabels[parts[0]] || (/[\u4e00-\u9fff]/.test(parts[0]) ? parts[0] : '业务报表') : ''
  return [{ label: prefix ? `${prefix} · ${label}` : label, value }]
})
export const ruleVersionText = (versions?: Record<string, string>): string => {
  if (versions && typeof versions === 'object') return Object.entries(versions).map(([key, value]) => `${categories.find(item => item.key === key)?.title || '分析规则'} ${value}`).join('；') || '未提供'
  return '未提供'
}
// 来源接口可能以内部编号回填sourceNo，界面只展示可读业务编号。
export const sourceNumber = (source: Pick<AiSource, 'sourceNo' | 'id' | 'projectId'>): string => {
  const value = source.sourceNo?.trim() || ''
  return !value || value === source.id || value === source.projectId || /^\d+$/.test(value) || /[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}|^[0-9a-f]{32}$/i.test(value) ? '' : value
}
export const sourceLabel = (value?: string) => {
  const names: Record<string, string> = { material: '领料', labor: '工费', expense: '费用申请', outsourcing: '外协', rework: '返工', freight: '运费', monthly_expense: '月度费用' }
  return value && (reportLabels[value] || names[value] || (/[\u4e00-\u9fff]/.test(value) ? value : '业务来源')) || '业务来源'
}
