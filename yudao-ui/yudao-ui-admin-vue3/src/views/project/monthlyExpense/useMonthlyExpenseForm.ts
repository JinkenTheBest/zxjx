import { computed, reactive, ref } from 'vue'
import { assertMonthlyPreview, type MonthlyExpensePreview, MonthlyExpenseApi, type MonthlyExpenseAction, type MonthlyExpenseRecord, type MonthlyExpenseType } from '@/api/project/monthlyExpense'
import { taxRateError, taxRateText } from '@/views/project/shared/taxMoney'

const actionName = { create: '录入', update: '修改', confirm: '确认' }
const safeId = (value: unknown): string => {
  if (typeof value === 'number' && (!Number.isSafeInteger(value) || value <= 0)) throw new Error('记录标识无效，请重新加载列表')
  if (!['string', 'number'].includes(typeof value) || !/^[1-9]\d*$/.test(String(value))) throw new Error('记录标识无效，请重新加载列表')
  return String(value)
}
const failureText = (cause: unknown, node: string) => {
  const message = (cause as { message?: unknown })?.message
  return typeof message === 'string' && message.startsWith('月度费用') && message.length < 180
    && !/[\r\n]|Exception|SQL|stack/i.test(message) ? message : `${node}失败：请核对网络、权限或接口提示后重试，当前输入已保留`
}
const validAmount = (value: string) => /^\d{1,16}(\.\d{1,2})?$/.test(value)

export function useMonthlyExpenseForm(allowed: (action: MonthlyExpenseAction) => boolean, saved: (action: MonthlyExpenseAction) => void) {
  const visible = ref(false), loading = ref(false), saving = ref(false), error = ref(''), notice = ref('')
  const preview = ref<MonthlyExpensePreview>()
  const mode = ref<MonthlyExpenseAction>('create'), target = ref<MonthlyExpenseRecord>()
  const form = reactive({ expenseMonth: '', expenseType: '' as MonthlyExpenseType | '', totalAmount: '', taxRate: '0' })
  const busy = computed(() => loading.value || saving.value)
  let targetId = '', generation = 0, disposed = false
  let request: { signature: string; requestId: string } | undefined
  const node = () => `月度费用${actionName[mode.value]}`
  const permitted = () => {
    if (allowed(mode.value)) return true
    error.value = `${node()}失败：没有${actionName[mode.value]}权限`
    return false
  }
  const readTarget = async (restart = false) => {
    const current = ++generation, id = targetId
    loading.value = true; preview.value = undefined
    try {
      const result = await MonthlyExpenseApi.get(id)
      if (disposed || current !== generation || !visible.value) return
      if (!permitted()) return
      if (safeId(result.record.id) !== id || !validAmount(result.record.totalAmount)
          || !['pending', 'confirmed'].includes(result.record.status)) throw new Error('月度费用记录数据无效')
      if (mode.value === 'confirm' && result.record.status !== 'pending') {
        target.value = undefined
        error.value = '月度费用确认失败：该费用已确认，请刷新列表查看'; return
      }
      if (mode.value === 'confirm') { assertMonthlyPreview(result.preview, result.record); preview.value = result.preview! }
      target.value = { ...result.record, id }
      Object.assign(form, {
        expenseMonth: result.record.expenseMonth,
        expenseType: result.record.expenseType,
        totalAmount: result.record.totalAmount,
        taxRate: taxRateText(result.record.taxRate)
      })
      request = undefined; error.value = ''
      notice.value = restart ? '已按最新金额重新填写，请核对后提交' : ''
    } catch (cause) {
      if (!disposed && current === generation) error.value = restart
        ? '月度费用重新填写失败：无法读取本笔最新记录，原草稿与金额基线已保留'
        : failureText(cause, `${node()}读取`)
    } finally { if (!disposed && current === generation) loading.value = false }
  }
  const open = async (action: MonthlyExpenseAction, id?: string | number) => {
    if (busy.value || disposed) return
    let nextId = ''
    try { if (action !== 'create') nextId = safeId(id) }
    catch (cause) { mode.value = action; error.value = `${node()}失败：${(cause as Error).message}`; visible.value = true; targetId = ''; target.value = undefined; request = undefined; return }
    const retain = !!error.value && mode.value === action && targetId === nextId && (action === 'create' || !!target.value)
    mode.value = action; visible.value = true
    if (!retain) { targetId = nextId; target.value = undefined; request = undefined; error.value = ''; notice.value = ''; Object.assign(form, { expenseMonth: '', expenseType: '', totalAmount: '', taxRate: '0' }) }
    if (!permitted()) return
    if (retain) return
    if (action !== 'create') await readTarget()
  }
  const close = () => { if (!busy.value) { visible.value = false; generation++ } }
  const restart = async () => {
    if (busy.value || !visible.value || mode.value === 'create' || !targetId || !permitted()) return
    await readTarget(true)
  }
  const save = async () => {
    if (busy.value || !visible.value || disposed || !permitted()) return
    const totalAmount = form.totalAmount.trim()
    if (mode.value !== 'confirm' && !validAmount(totalAmount)) {
      error.value = `${node()}失败：金额必须非负，最多16位整数和2位小数`; return
    }
    const taxError = taxRateError(form.taxRate)
    if (mode.value !== 'confirm' && taxError) {
      error.value = `${node()}失败：${taxError}`; return
    }
    if (mode.value === 'create' && (!/^\d{4}-(0[1-9]|1[0-2])$/.test(form.expenseMonth) || !['manufacturing', 'social_insurance'].includes(form.expenseType))) {
      error.value = '月度费用录入失败：请选择有效的费用月份和费用类型'; return
    }
    if (mode.value !== 'create' && !target.value) {
      if (!error.value) error.value = `${node()}失败：请先重新读取本笔费用`
      return
    }
    if (mode.value === 'confirm' && !preview.value) { error.value = '月度费用确认失败：请先读取并核对分摊预览'; return }
    const action = mode.value
    const entry = { totalAmount, taxRate: taxRateText(form.taxRate) }
    const create = { expenseMonth: form.expenseMonth, expenseType: form.expenseType as MonthlyExpenseType, ...entry }
    const record = target.value
    const baseline = record && {
      id: record.id,
      expectedTotalAmount: record.totalAmount,
      expectedTaxRate: taxRateText(record.taxRate),
      expectedAllocationVersion: record.allocationVersion
    }
    const content = action === 'create' ? create : action === 'update' ? { ...baseline, ...entry } : baseline
    const signature = JSON.stringify({ action, ...content })
    if (request?.signature !== signature) request = { signature, requestId: crypto.randomUUID() }
    const requestId = request.requestId
    saving.value = true; error.value = ''; notice.value = ''
    try {
      if (action === 'create') safeId(await MonthlyExpenseApi.create({ ...create, requestId }))
      else {
        const command = { ...baseline!, requestId }
        const result = action === 'update' ? await MonthlyExpenseApi.update({ ...command, ...entry }) : await MonthlyExpenseApi.confirm(command)
        if (result !== true) throw new Error('接口未确认成功')
      }
      if (disposed) return
      visible.value = false; request = undefined; target.value = undefined
      saved(action)
    } catch (cause) { if (!disposed) error.value = failureText(cause, node()) }
    finally { if (!disposed) saving.value = false }
  }
  const dispose = () => { disposed = true; generation++; visible.value = false; loading.value = false; saving.value = false }
  return { preview, visible, loading, saving, busy, error, notice, mode, target, form, open, close, restart, save, dispose }
}
