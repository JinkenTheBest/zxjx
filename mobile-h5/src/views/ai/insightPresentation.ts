export const reportLabels: Record<string, string> = {
  overdue_projects: '逾期项目', project_progress: '项目执行总览', project_status: '项目执行总览', project_rank: '项目执行总览',
  receipt_trend: '回款趋势', work_hours: '工时统计', profit_rank: '项目利润分析', cost_structure: '成本结构',
  material: '领料分析', warning_list: '库存预警', expense: '费用分析'
}
export const metricLabels: Record<string, string> = {
  incompleteProjectCount: '合同金额待补充项目', analyzedProjectCount: '可完整分析项目',
  visibleMaterialCount: '物料数', analyzableMaterialCount: '可分析物料数', incompleteMaterialCount: '库存数据待补充', totalWarningCount: '预警物料数', highWarningCount: '低于安全库存', mediumWarningCount: '接近安全库存',
  visibleProjectCount: '可见项目数', inProgressProjectCount: '进行中项目数', completedProjectCount: '已完成项目数', overdueProjectCount: '逾期项目数',
  averageProgressPercent: '平均进度', totalContractAmount: '合同总额', totalReceivedAmount: '累计回款', totalCostAmount: '累计成本', totalProfitAmount: '回款利润', totalWorkHours: '累计工时',
  contractAmount: '合同金额', receivedAmount: '回款金额', profitAmount: '回款利润', profitRate: '回款利润率', averageProfitRate: '平均回款利润率', progressPercent: '进度', progressRate: '进度比例', receivedRate: '回款比例',
  materialAmount: '材料成本', expenseAmount: '费用金额', otherAmount: '其他成本', laborAmount: '人工成本', laborWorkHours: '人工工时',
  totalCostRate: '成本占比', materialCostRate: '材料成本占比', expenseCostRate: '费用占比', costLedgerCount: '成本流水数', expenseApplicationCount: '费用申请数',
  totalCostRateMediumThreshold: '成本中风险阈值', totalCostRateHighThreshold: '成本高风险阈值', paymentLagThreshold: '回款滞后阈值',
  safeStock: '安全库存', currentStock: '当前库存', availableStock: '可用库存', safeStockGap: '安全库存缺口', maxStock: '库存上限', maxStockGap: '超储数量',
  recentDays: '近期天数', recentOutboundCount: '近期出库次数', recentOutboundQty: '近期出库数量', frequentOutboundCountThreshold: '频繁出库阈值', backlogDaysThreshold: '积压天数阈值',
  itemCount: '明细数', totalQty: '总数量', totalAmount: '总金额', shortageItemCount: '短缺明细数', overReferencePriceItemCount: '超参考价明细数', referencePriceRateMediumThreshold: '参考价中风险阈值',
  reportCode: '报表类型', reportName: '报表名称', rowCount: '记录数', numericMetricCount: '数值指标数', totalMetricValue: '指标合计', maxMetricValue: '最大指标值', maxMetricLabel: '最大指标项',
  currentCostAmount: '当前成本', projectedCostAmount: '预计成本', applyAmount: '申请金额', remainingBudget: '剩余预算', projectedCostRate: '预计成本占比', applyAmountRate: '申请金额占比',
  applyAmountRateMediumThreshold: '申请金额中风险阈值', applyAmountRateHighThreshold: '申请金额高风险阈值', projectedCostRateHighThreshold: '预计成本高风险阈值',
  amount: '金额', amountRate: '金额占比', sourceCount: '来源数', applyNo: '申请单号', requisitionNo: '领料单号', approvalStatus: '审批状态', status: '项目状态', costType: '费用类型',
  projectCode: '项目编号', projectName: '项目名称', materialCode: '物料编码', materialName: '物料名称', specModel: '规格型号', unit: '单位',
  planFinishDate: '计划完成日期', bizDate: '业务日期', latestOutboundTime: '最近出库时间', dimension: '统计维度', itemName: '项目名称', metricName: '指标名称', metricValue: '指标值', metricUnit: '指标单位',
  filename: '文件名', sheetName: '工作表', remark: '备注'
}

