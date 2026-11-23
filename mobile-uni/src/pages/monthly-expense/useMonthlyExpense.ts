import { computed, reactive, ref } from 'vue'
import { assertMonthlyPreview, type MonthlyExpensePreview, MonthlyExpenseApi, type MonthlyExpenseAction, type MonthlyExpenseCreate, type MonthlyExpenseDetail, type MonthlyExpenseHistory, type MonthlyExpenseMonthly, type MonthlyExpenseRecord, type MonthlyExpenseType } from '@/api/monthlyExpense'
import { createRequestId } from '@/domain/businessDisplay'
import { normalizeLongId } from '@/domain/longId'
import { savedTaxRate, taxRateError } from '@/domain/taxAmount'

const actionName = { create: '录入', update: '修改', confirm: '确认' }
const validAmount = (value: string) => /^\d{1,16}(\.\d{1,2})?$/.test(value)
const objectValue = (value: unknown): value is Record<string, unknown> => !!value && typeof value === 'object' && !Array.isArray(value)
const stringId = (value: unknown) => typeof value === 'string' && normalizeLongId(value) === value
const monthValue = (value: unknown) => typeof value === 'string' && /^\d{4}-(0[1-9]|1[0-2])$/.test(value)
const expenseType = (value: unknown) => value === 'manufacturing' || value === 'social_insurance'
const decimalValue = (value: unknown, signed = false): value is string => typeof value === 'string' && (signed ? /^-?\d+(\.\d+)?$/ : /^\d+(\.\d+)?$/).test(value)
const validRecord = (value: unknown): boolean => objectValue(value) && stringId(value.id) && stringId(value.groupId)
  && monthValue(value.expenseMonth) && expenseType(value.expenseType) && typeof value.totalAmount === 'string' && validAmount(value.totalAmount)
  && (value.taxRate == null || (decimalValue(value.taxRate) && !taxRateError(value.taxRate)))
  && (value.netTotalAmount == null || (typeof value.netTotalAmount === 'string' && /^\d{1,16}(\.\d{1,8})?$/.test(value.netTotalAmount)))
  && (value.status === 'pending' || value.status === 'confirmed') && decimalValue(value.monthlyTotalAmount) && typeof value.allocationVersion === 'string'
const validMonthly = (value: unknown): boolean => objectValue(value) && stringId(value.groupId) && monthValue(value.expenseMonth) && expenseType(value.expenseType)
  && typeof value.version === 'string' && ['confirmedTotalAmount', 'totalBasis', 'projectAmount', 'companyAmount', 'allocatedTotal'].every((key) => decimalValue(value[key]))
  && Array.isArray(value.allocations) && value.allocations.every((row) => objectValue(row) && stringId(row.projectId)
    && typeof row.projectCode === 'string' && typeof row.projectName === 'string'
    && ['basis', 'ratio', 'unroundedAmount', 'roundedAmount', 'amount'].every((key) => decimalValue(row[key])) && decimalValue(row.tailAdjustment, true))
const validSnapshot = (value: unknown): boolean => objectValue(value) && (value.record == null || validRecord(value.record)) && (value.monthly == null || validMonthly(value.monthly))
// 后端统一将 LocalDateTime 序列化为毫秒时间戳；保留原字符串和数组响应格式。
const validHistoryTime = (value: unknown): boolean => typeof value === 'string' || Array.isArray(value)
  || (typeof value === 'number' && Number.isSafeInteger(value) && Number.isFinite(new Date(value).getTime()))
const validPage = (value: unknown): value is { list: unknown[]; total: number } => objectValue(value) && Array.isArray(value.list) && typeof value.total === 'number' && Number.isSafeInteger(value.total) && value.total >= 0
export function assertMonthlyExpensePage(value: unknown): asserts value is { list: MonthlyExpenseRecord[]; total: number } {
  if (!validPage(value) || !value.list.every(validRecord)) throw new Error('月度费用列表读取失败：服务返回的费用列表结构无效，请重试')
}
export function assertMonthlyExpenseDetail(value: unknown): asserts value is MonthlyExpenseDetail {
  if (!objectValue(value) || !validRecord(value.record) || !(value.monthly === null || validMonthly(value.monthly))) throw new Error('月度费用详情读取失败：服务返回的费用或分摊结构无效，请重试')
  const detail = value as unknown as MonthlyExpenseDetail
  if (detail.record.status === 'pending') assertMonthlyPreview(detail.preview, detail.record)
}
export function assertMonthlyExpenseHistory(value: unknown): asserts value is { list: MonthlyExpenseHistory[]; total: number } {
  if (!validPage(value) || !value.list.every((item) => objectValue(item) && stringId(item.id) && typeof item.actionName === 'string'
    && validHistoryTime(item.operateTime) && validSnapshot(item.beforeSnapshot) && validSnapshot(item.afterSnapshot))) {
    throw new Error('月度费用历史读取失败：服务返回的操作记录结构无效，请重试')
  }
}
export const formatMonthlyMonth = (value: string): string => monthValue(value) ? `${value.slice(0, 4)}年${value.slice(5).replace(/^0/, '')}月` : value
export const monthlyFailure = (cause: unknown, node: string): string => {
  const message = (cause as { message?: unknown })?.message
  return typeof message === 'string' && message.startsWith('月度费用') && message.length < 180 && !/[\r\n]|Exception|SQL|stack/i.test(message)
    ? message : `${node}失败：请核对网络、权限或接口提示后重试`
}
// 只读比例展示：服务端0～1小数点右移两位，不计算分摊或改变提交值。
export const formatMonthlyRatio = (value: string): string => {
  const match = /^(\d+)(?:\.(\d+))?$/.exec(value)
  if (!match) return '—'
  const fraction = (match[2] || '').padEnd(2, '0')
  const integer = (match[1] + fraction.slice(0, 2)).replace(/^0+(?=\d)/, '')
  const rest = fraction.slice(2, 4).replace(/0+$/, '')
  return `${integer}${rest ? `.${rest}` : ''}%`
}

export function useMonthlyExpense(allowed: (action: MonthlyExpenseAction | 'query') => boolean, saved: (action: MonthlyExpenseAction, id: string) => void | Promise<void>) {
  const visible = ref(false), loading = ref(false), saving = ref(false), error = ref(''), notice = ref(''), completed = ref(false)
  const preview = ref<MonthlyExpensePreview>()
  const mode = ref<MonthlyExpenseAction>('create'), target = ref<MonthlyExpenseRecord>()
  const form = reactive({ expenseMonth: '', expenseType: '' as MonthlyExpenseType | '', totalAmount: '', taxRate: '0' })
  const busy = computed(() => loading.value || saving.value)
  let targetId = '', generation = 0, disposed = false
  let request: { signature: string; requestId: string } | undefined
  const node = () => `月度费用${actionName[mode.value]}`
  const permitted = () => {
    if (allowed(mode.value) && (mode.value === 'create' || allowed('query'))) return true
    error.value = `${node()}失败：没有${mode.value !== 'create' && !allowed('query') ? '查看' : actionName[mode.value]}权限`
    return false
  }
  const readTarget = async (restart = false) => {
    const current = ++generation, id = targetId
    loading.value = true; preview.value = undefined
    try {
      const result = await MonthlyExpenseApi.get(id)
      if (disposed || current !== generation || !visible.value || !permitted()) return
      assertMonthlyExpenseDetail(result)
      if (normalizeLongId(result.record.id) !== id || typeof result.record.totalAmount !== 'string' || !validAmount(result.record.totalAmount) || !['pending', 'confirmed'].includes(result.record.status)) throw new Error('记录数据无效')
      if (mode.value === 'confirm' && result.record.status !== 'pending') {
        target.value = undefined; error.value = '月度费用确认失败：该费用已确认，请刷新查看'; return
      }
      if (mode.value === 'confirm') { assertMonthlyPreview(result.preview, result.record); preview.value = result.preview! }
      target.value = { ...result.record, id }
      Object.assign(form, { expenseMonth: result.record.expenseMonth, expenseType: result.record.expenseType, totalAmount: result.record.totalAmount, taxRate: savedTaxRate(result.record.taxRate) })
      request = undefined; error.value = ''; notice.value = restart ? '已按最新金额重新填写，请核对后提交' : ''
    } catch (cause) {
      if (!disposed && current === generation) error.value = restart ? '月度费用重新填写失败：无法读取最新记录，原草稿与金额基线已保留' : monthlyFailure(cause, `${node()}读取`)
    } finally { if (!disposed && current === generation) loading.value = false }
  }
  const open = async (action: MonthlyExpenseAction, id?: unknown) => {
    if (busy.value || disposed) return
    const nextId = action === 'create' ? '' : normalizeLongId(id)
    const retain = !!error.value && mode.value === action && targetId === nextId && (action === 'create' || !!target.value)
    mode.value = action; visible.value = true
    if (nextId === undefined) { error.value = `${node()}失败：记录标识无效，请返回列表`; target.value = undefined; targetId = ''; return }
    if (!retain) { targetId = nextId; target.value = undefined; request = undefined; error.value = ''; notice.value = ''; completed.value = false; Object.assign(form, { expenseMonth: '', expenseType: '', totalAmount: '', taxRate: '0' }) }
    if (!permitted() || retain) return
    if (action !== 'create') await readTarget()
  }
  const close = () => { if (!busy.value) { visible.value = false; generation++ } }
  const restart = async () => {
    if (busy.value || !visible.value || disposed || mode.value === 'create' || !targetId || !permitted()) return
    await readTarget(true)
  }
  const save = async () => {
    if (busy.value || !visible.value || completed.value || disposed || !permitted()) return
    const totalAmount = form.totalAmount.trim()
    if (mode.value !== 'confirm' && !validAmount(totalAmount)) { error.value = `${node()}失败：金额必须非负，最多16位整数和2位小数`; return }
    const rateError = taxRateError(form.taxRate)
    if (mode.value !== 'confirm' && rateError) { error.value = `${node()}失败：${rateError}`; return }
    const taxRate = savedTaxRate(form.taxRate)
    if (mode.value === 'create' && (!/^\d{4}-(0[1-9]|1[0-2])$/.test(form.expenseMonth) || !['manufacturing', 'social_insurance'].includes(form.expenseType))) { error.value = '月度费用录入失败：请选择有效的费用月份和费用类型'; return }
    if (mode.value !== 'create' && !target.value) { if (!error.value) error.value = `${node()}失败：请先重新读取本笔费用`; return }
    if (mode.value === 'confirm' && !preview.value) { error.value = '月度费用确认失败：请先读取并核对分摊预览'; return }
    const action = mode.value
    const baseline = target.value && { id: target.value.id, expectedTotalAmount: target.value.totalAmount,
      expectedTaxRate: savedTaxRate(target.value.taxRate), expectedAllocationVersion: target.value.allocationVersion }
    const content = action === 'create' ? { expenseMonth: form.expenseMonth, expenseType: form.expenseType as MonthlyExpenseType, totalAmount, taxRate }
      : { ...baseline, ...(action === 'update' ? { totalAmount, taxRate } : {}) }
    const signature = JSON.stringify({ action, ...content })
    if (request?.signature !== signature) request = { signature, requestId: createRequestId('monthly-expense') }
    saving.value = true; error.value = ''; notice.value = ''
    let id = target.value?.id || ''
    try {
      if (action === 'create') {
        const created = normalizeLongId(await MonthlyExpenseApi.create({ ...content, requestId: request.requestId } as MonthlyExpenseCreate))
        if (!created) throw new Error('接口未返回有效记录编号')
        id = created
      } else {
        const command = { ...baseline!, requestId: request.requestId }
        const result = action === 'update' ? await MonthlyExpenseApi.update({ ...command, totalAmount, taxRate }) : await MonthlyExpenseApi.confirm(command)
        if (result !== true) throw new Error('接口未确认成功')
      }
    } catch (cause) {
      if (!disposed) { error.value = `${monthlyFailure(cause, node())}；当前输入已保留`; saving.value = false }
      return
    }
    if (disposed) return
    completed.value = true; visible.value = false; request = undefined; target.value = undefined
    notice.value = `月度费用${actionName[action]}成功`
    try { await saved(action, id) }
    catch { if (!disposed) notice.value = `月度费用${actionName[action]}已成功，后续页面刷新失败，请返回列表查看最新结果` }
    finally { if (!disposed) saving.value = false }
  }
  const dispose = () => { disposed = true; generation++; visible.value = false; loading.value = false; saving.value = false }
  return { preview, visible, loading, saving, error, notice, completed, mode, target, form, busy, open, close, restart, save, dispose }
}

export function useMonthlyExpenseDetail(recordId: () => string, allowed: () => boolean, sourceGroupId: () => string = () => '') {
  const detail = ref<MonthlyExpenseDetail>(), loading = ref(false), error = ref('')
  const group = ref<MonthlyExpenseMonthly>()
  const currentGroupId = () => group.value?.groupId || detail.value?.record.groupId
  const context = () => `${recordId()}:${sourceGroupId()}`
  const history = ref<MonthlyExpenseHistory[]>([]), historyLoading = ref(false), historyError = ref(''), historyPage = ref(1), historyTotal = ref(0)
  let generation = 0, historyGeneration = 0, disposed = false
  const clear = () => { detail.value = undefined; group.value = undefined; history.value = []; historyTotal.value = 0 }
  const loadHistory = async () => {
    const current = ++historyGeneration, key = context(), groupId = currentGroupId()
    if (disposed) return
    if (!allowed()) { clear(); historyLoading.value = false; error.value = '月度费用详情读取失败：没有查看权限'; historyError.value = '月度费用历史读取失败：没有查看权限'; return }
    if (!groupId || (sourceGroupId() ? groupId !== sourceGroupId() : detail.value?.record.id !== recordId())) return
    historyLoading.value = true; historyError.value = ''
    try {
      const page = await MonthlyExpenseApi.historyPage({ groupId, pageNo: historyPage.value, pageSize: 10 })
      if (disposed || current !== historyGeneration || key !== context() || groupId !== currentGroupId()) return
      if (!allowed()) { clear(); error.value = '月度费用详情读取失败：没有查看权限'; historyError.value = '月度费用历史读取失败：没有查看权限'; return }
      assertMonthlyExpenseHistory(page)
      if (sourceGroupId()) for (const item of page.list) for (const snapshot of [item.beforeSnapshot, item.afterSnapshot]) {
        if ((snapshot.record && snapshot.record.groupId !== groupId) || (snapshot.monthly && snapshot.monthly.groupId !== groupId)) throw new Error('历史分组不匹配')
      }
      history.value = page.list; historyTotal.value = page.total
    } catch (cause) {
      if (!disposed && current === historyGeneration && key === context()) {
        if (!allowed()) { clear(); error.value = '月度费用详情读取失败：没有查看权限'; historyError.value = '月度费用历史读取失败：没有查看权限'; return }
        history.value = []; historyTotal.value = 0; historyError.value = monthlyFailure(cause, '月度费用历史读取')
      }
    } finally { if (!disposed && current === historyGeneration) historyLoading.value = false }
  }
  const load = async (): Promise<boolean> => {
    const current = ++generation, id = recordId(), groupId = sourceGroupId(), key = context()
    historyGeneration++; historyLoading.value = false
    if (disposed) return false
    if (!allowed()) { clear(); loading.value = false; error.value = '月度费用详情读取失败：没有查看权限'; return false }
    if (!!id === !!groupId || !normalizeLongId(groupId || id)) { clear(); error.value = '月度费用详情读取失败：请提供一个有效的单笔或分组标识'; return false }
    loading.value = true; error.value = ''
    try {
      const result = groupId ? await MonthlyExpenseApi.getGroup(groupId) : await MonthlyExpenseApi.get(id)
      if (disposed || current !== generation || key !== context()) return false
      if (!allowed()) { clear(); error.value = '月度费用详情读取失败：没有查看权限'; return false }
      const previousGroup = currentGroupId()
      if (groupId) {
        if (!validMonthly(result) || (result as MonthlyExpenseMonthly).groupId !== groupId) throw new Error('月费分组结果不匹配')
        group.value = result as MonthlyExpenseMonthly; detail.value = undefined
      } else {
        assertMonthlyExpenseDetail(result)
        if (result.record.id !== id) throw new Error('记录不匹配')
        detail.value = result; group.value = undefined
      }
      if (previousGroup !== currentGroupId()) historyPage.value = 1
      history.value = []; historyTotal.value = 0
      await loadHistory()
      return !disposed && current === generation && key === context() && allowed() && !!(detail.value || group.value) && !error.value
    } catch (cause) {
      if (!disposed && current === generation && key === context()) { clear(); error.value = monthlyFailure(cause, '月度费用详情读取') }
      return false
    } finally { if (!disposed && current === generation) loading.value = false }
  }
  const dispose = () => { disposed = true; generation++; historyGeneration++; clear() }
  return { detail, group, loading, error, history, historyLoading, historyError, historyPage, historyTotal, load, loadHistory, dispose }
}
