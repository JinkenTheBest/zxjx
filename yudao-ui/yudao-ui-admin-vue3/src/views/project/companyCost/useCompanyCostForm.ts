import { ref, reactive } from 'vue'
import { CompanyCostApi } from '@/api/project/companyCost'
import { taxRateError, taxRateText } from '@/views/project/shared/taxMoney'

export const useCompanyCostForm = (allowed: () => boolean, saved: () => void) => {
  const visible = ref(false), saving = ref(false), error = ref('')
  const form = reactive({ occurDate: '', costType: '', amount: '', taxRate: '0', purpose: '', remark: '' })
  let requestId = ''
  const open = () => {
    if (saving.value) return
    error.value = ''
    if (!allowed()) { error.value = '公司成本录入失败：没有操作权限'; return }
    const now = new Date()
    const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
    Object.assign(form, { occurDate: today, costType: '', amount: '', taxRate: '0', purpose: '', remark: '' })
    requestId = crypto.randomUUID()
    visible.value = true
  }
  const save = async () => {
    if (saving.value) return
    error.value = ''
    if (!allowed()) { error.value = '公司成本提交失败：没有操作权限'; return }
    if (!/^\d{4}-\d{2}-\d{2}$/.test(form.occurDate) || !Number.isFinite(Date.parse(form.occurDate))
        || new Date(form.occurDate).toISOString().slice(0, 10) !== form.occurDate) {
      error.value = '公司成本提交失败：请选择有效的费用日期'; return
    }
    if (!form.costType.trim()) { error.value = '公司成本提交失败：请填写费用类型'; return }
    if (!/^\d{1,16}(\.\d{1,2})?$/.test(form.amount.trim())) {
      error.value = '公司成本提交失败：金额必须非负且最多16位整数和2位小数'; return
    }
    const taxError = taxRateError(form.taxRate)
    if (taxError) { error.value = `公司成本提交失败：${taxError}`; return }
    saving.value = true
    try {
      const id = await CompanyCostApi.create({ ...form, amount: form.amount.trim(), taxRate: taxRateText(form.taxRate), requestId })
      if (id == null || id === '') throw new Error('未返回公司成本记录编号')
      visible.value = false
      saved()
    } catch {
      error.value = '公司成本提交未完成：请核对接口提示或网络后重试，当前输入已保留'
    } finally { saving.value = false }
  }
  const beforeClose = (done: () => void) => { if (!saving.value) done() }
  return { visible, saving, error, form, open, save, beforeClose }
}
