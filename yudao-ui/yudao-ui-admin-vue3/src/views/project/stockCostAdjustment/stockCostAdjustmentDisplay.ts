import { formatBatchQuantity, formatBatchPrice, formatBatchAmount } from '@/views/project/warehouse/warehouseBatchDisplay'
import { taxRateText } from '@/views/project/shared/taxMoney'
import type { StockCostAdjustmentSummary } from '@/api/project/stockCostAdjustment'

const format = (value: string | null, formatter: (value: string) => string, signed: boolean): string => {
  if (value === null) return '—'
  if (typeof value !== 'string') throw new Error('库存成本调整展示失败：数值格式异常')
  const negative = signed && value.startsWith('-')
  try {
    const result = formatter(negative ? value.slice(1) : value)
    return negative && /[1-9]/.test(result) ? '-' + result : result
  } catch {
    throw new Error('库存成本调整展示失败：数值格式异常')
  }
}
export const formatCostQuantity = (value: string | null): string => format(value, formatBatchQuantity, true)
export const formatCostPrice = (value: string | null): string => format(value, formatBatchPrice, false)
export const formatCostAmount = (value: string | null): string => format(value, formatBatchAmount, true)
export const formatTargetUnitPrice = (adjustment: Pick<StockCostAdjustmentSummary, 'targetUnitPrice' | 'netTargetUnitPrice' | 'effectiveTargetUnitPrice'>) =>
  formatCostPrice(adjustment.netTargetUnitPrice ?? adjustment.effectiveTargetUnitPrice ?? adjustment.targetUnitPrice)
export const formatCostTaxRate = (value?: string | null) => value == null ? '—' : `${taxRateText(value)}%`

const reasons = [
  '仅未提交的成本调整草稿可以删除', '草稿删除失败，请刷新核对状态', '未确认删除结果',
  '批次查询参数无效', '返回记录不属于所选仓库', '返回记录不属于所选批次',
  '所选批次不是可调价的采购入库来源，或没有来源查看权限',
  '返回记录不属于当前仓库或批次', '缺少当前仓库', '改价详情不属于当前仓库',
  '审批任务详情读取失败，请刷新后重试',
  "独立审批流程尚未启用或配置，请完成配置后提交", "当前用户没有成本调整查看权限", "当前用户没有成本调整发起权限", "当前用户没有成本调整提交权限", "调整单编号无效", "批次有效价格或版本异常", "原操作日志已失效", "原操作日志快照缺失", "原操作日志快照不可读取", "已入账计价凭证或审核事实缺失", "原红蓝计价事实异常", "原入账操作审计缺失或重复", "原领料影响集合审计缺失", "原影响集合审计异常", "原领料影响事实异常", "原领料影响集合缺失或存在额外记录", "未入账申请存在计价或成本影响事实", "原计价凭证已失效", "原领料影响已失效", "分页参数无效", "调整状态无效", "租户信息缺失", "申请与真实流程实例、租户或业务主键不一致", "仅可提交的草稿允许预览审批流程", "审批流程预览读取失败，请核对配置", "当前用户不是该阶段的实际办理人或没有办理权限", "原仓库核对价格或版本缺失", "下一审批节点读取失败，请刷新后重试", "下一审批节点与成本调整阶段不一致，请刷新后重试", "未返回下一审批节点", "返回任务与当前任务不一致",
  '返回数据格式异常', '返回申请与当前单据不一致', '查询参数无效', '保存参数无效', '审批参数无效', '提交参数无效',
  '请求幂等键无效，最多64个字符', '正式单价必须大于0且最多8位小数', '调整原因必须为1至500个字符', '办理人选择无效',
  '税率须为 0 至 100，最多保留 8 位小数', '税率格式无效，最多8位小数', '已保存的正税率不可修改',
  '未确认保存结果', '未确认提交结果', '未确认审批结果', '未返回提交预览', '数值格式异常',
  '审批流程未发布或已停用，请完成配置后提交', '审批流程模型不存在，请完成配置', '审批流程模型不存在',
  '请选择已发布的审批流程',
  '请配置仓库核对、财务审核两个业务人工节点', '业务阶段须逐轮同步人工办理',
  '成本调整业务节点必须配置人工审批', '拒绝必须结束原申请，重核使用结果回路', '成本调整节点不能配置自动办理',
  '仓库核对后必须进入财务审核', '财务审核后必须进入结果网关', '缺少成本调整结果排他网关',
  '结果网关须有入账结束和回仓重核两条分支', '请按服务端入账结果配置结束与回仓重核条件', '流程必须从仓库核对开始',
  '仅草稿可以修改，拒绝后请另建申请', '草稿请求键不能变更', '调整单不存在或无权访问',
  '调整单不存在或不属于当前租户', '原采购入库批次或数量已变化', '原入库批次关联不完整',
  '事实读取失败，请重试或联系管理员核对', '当前申请存在重复办理任务', '任务不属于当前申请或当前用户'
]
const missingFixedNodes = /^已发布的审批流程缺少(?:“仓库核对”(?:、“财务审核”)?(?:、“入账结果”)?|“财务审核”(?:、“入账结果”)?|“入账结果”)节点，请联系管理员修正流程配置$/

const stockCostErrorDetail = (message: string): string => {
  const normalized = message.replace(/ 当前数据没有变化，请根据提示调整后重试。$/, '')
  const prefix = /^库存成本调整(?:(?:查询|流程|请求|展示|提交)?失败)?：/.exec(normalized)?.[0]
  return prefix ? normalized.slice(prefix.length) : ''
}

export const stockCostMissingRoleMessage = (message: string): string | undefined => {
  const detail = stockCostErrorDetail(message)
  if (!missingFixedNodes.test(detail) && detail !== '缺少成本调整结果排他网关') return undefined
  const roles: string[] = []
  if (detail.includes('“仓库核对”')) roles.push('库管')
  if (detail.includes('“财务审核”')) roles.push('财务')
  return roles.length ? `审批流程缺少${roles.join('、')}角色` : '改价审批配置不完整'
}

export const stockCostError = (node: string, cause: unknown, options?: { missingNodesAsRoles: boolean }): string => {
  const message = typeof cause === 'string' ? cause : cause instanceof Error ? cause.message : ''
  const detail = stockCostErrorDetail(message)
  const known = reasons.includes(detail) || missingFixedNodes.test(detail)
  let reason = known ? detail : '服务暂时不可用，请稍后重试'
  if (!known && /没有.*权限|无权限|暂时不能进行|开通相应权限|permission|403/i.test(message)) reason = '没有操作权限，请联系管理员'
  else if (!known && /timeout|超时|等待时间过长|是否更新暂时无法确认/i.test(message)) reason = '操作结果暂时无法确认，请刷新核对后重试'
  else if (!known && /network|failed to fetch|网络/i.test(message)) reason = '网络异常，请检查连接后刷新核对'
  console.error(node + '：' + reason, cause)
  const roleMessage = options?.missingNodesAsRoles ? stockCostMissingRoleMessage(message) : undefined
  return roleMessage ?? `${node}：${reason}`
}
