import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import type { ProjectDispatchHistoryVO } from '@/api/mobileProjectBusiness'

const snapshotLabels: Record<string, string> = {
  assignment: '责任分配',
  processCode: '工序编号',
  processName: '工序名称',
  sortNo: '排序',
  weightPercent: '工序权重',
  progressPercent: '工序进度',
  status: '任务状态',
  transferProgress: '转移进度',
  ownerDeptName: '责任部门',
  ownerUserName: '责任人',
  supplementOwnerDeptName: '补派部门',
  supplementOwnerUserName: '补派责任人',
  startTime: '实际开始时间',
  finishTime: '实际完成时间',
  planStartDate: '计划开始日期',
  planFinishDate: '计划完成日期',
  createTime: '创建时间',
  updateTime: '更新时间',
  operateTime: '操作时间',
  customData: '自定义字段',
  remark: '备注',
  reason: '原因'
}
const processStatusLabels: Record<string, string> = {
  pending: '待开工',
  in_progress: '进行中',
  paused: '已暂停',
  pending_review: '待交接审核',
  finished: '已完工',
  rework: '返工',
  canceled: '已取消'
}
const dateKeys = new Set(['planStartDate', 'planFinishDate'])
const timeKeys = new Set(['startTime', 'finishTime', 'createTime', 'updateTime', 'operateTime'])
const ownerKeys: Record<string, string> = {
  ownerDeptId: 'ownerDeptName',
  ownerUserId: 'ownerUserName',
  supplementOwnerDeptId: 'supplementOwnerDeptName',
  supplementOwnerUserId: 'supplementOwnerUserName'
}

// 自定义字段无日期/枚举元数据，按用户原值展示，不把自由数组猜成日期。
export const formatFreeValue = (value: unknown): string => {
  if (value == null || value === '') return '-'
  if (Array.isArray(value)) return value.length ? value.map(formatFreeValue).join('、') : '-'
  if (typeof value === 'object')
    return (
      Object.entries(value)
        .map(([key, item]) => `${key}：${formatFreeValue(item)}`)
        .join('；') || '-'
    )
  if (typeof value === 'boolean') return value ? '是' : '否'
  return String(value)
}

const storedOwnerName = (
  snapshot: Record<string, unknown>,
  key: string,
  row: ProjectDispatchHistoryVO,
  side: 'before' | 'after'
) => {
  const nameKey = ownerKeys[key]
  const ownName = snapshot[nameKey]
  if (typeof ownName === 'string' && ownName.trim()) return ownName.trim()
  const id = snapshot[key]
  if (id == null || id === '') return '未分配'
  const supplemental = key.startsWith('supplement')
  const before = side === 'before' || (!supplemental && row.actionType === 'supplement')
  const isUser = key.endsWith('UserId')
  const storedId = before
    ? isUser
      ? row.fromOwnerUserId
      : row.fromOwnerDeptId
    : isUser
      ? row.toOwnerUserId
      : row.toOwnerDeptId
  const name = before
    ? isUser
      ? row.fromOwnerUserName
      : row.fromOwnerDeptName
    : isUser
      ? row.toOwnerUserName
      : row.toOwnerDeptName
  return storedId != null && String(storedId) === String(id) && name?.trim()
    ? name.trim()
    : '名称不可用'
}

export const getSnapshotEntries = (
  snapshot: Record<string, unknown> | undefined,
  row: ProjectDispatchHistoryVO,
  side: 'before' | 'after'
): Array<{ key: string; label: string; value: string }> => {
  if (!snapshot || Array.isArray(snapshot) || typeof snapshot !== 'object') return []
  const entries: Array<{ key: string; label: string; value: string }> = []
  for (const [key, value] of Object.entries(snapshot)) {
    const nameKey = Object.prototype.hasOwnProperty.call(ownerKeys, key)
      ? ownerKeys[key]
      : undefined
    if (nameKey) {
      entries.push({
        key: nameKey,
        label: snapshotLabels[nameKey],
        value: storedOwnerName(snapshot, key, row, side)
      })
      continue
    }
    if (!Object.prototype.hasOwnProperty.call(snapshotLabels, key)) continue
    if (
      Object.entries(ownerKeys).some(
        ([idKey, field]) => field === key && Object.prototype.hasOwnProperty.call(snapshot, idKey)
      )
    )
      continue
    let display: string
    if (key === 'assignment') {
      display =
        value && typeof value === 'object' && !Array.isArray(value)
          ? getSnapshotEntries(value as Record<string, unknown>, row, side)
              .map((entry) => `${entry.label}：${entry.value}`)
              .join('；') || '无可展示字段'
          : value == null
            ? '-'
            : '快照格式异常'
    } else if (key === 'status')
      display =
        value == null || value === ''
          ? '-'
          : Object.prototype.hasOwnProperty.call(processStatusLabels, String(value))
            ? processStatusLabels[String(value)]
            : '未知状态'
    else if (dateKeys.has(key))
      display = formatDisplayDate(value, value == null || value === '' ? '-' : '日期异常')
    else if (timeKeys.has(key))
      display = formatDisplayDateTime(value, value == null || value === '' ? '-' : '时间异常')
    else
      display =
        key !== 'customData' && value != null && typeof value === 'object'
          ? '快照格式异常'
          : formatFreeValue(value)
    entries.push({ key, label: snapshotLabels[key], value: display })
  }
  return entries
}
