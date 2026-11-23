import { ref, reactive, computed } from 'vue'
import { FreightApi } from '@/api/project/freight'
import { calculateNetAmount, formatTaxMoney, sumEffectiveAmounts, taxRateError } from '@/views/project/shared/taxMoney'

// 含税原额按分核对，税后分配按八位精度汇总。
const validGrossAmount = (value: string) => /^\d{1,16}(\.\d{1,2})?$/.test(value.trim())
const cents = (value: string): bigint => {
  if (!validGrossAmount(value)) throw new Error('金额必须非负且最多16位整数和2位小数')
  const [whole, fraction = ''] = value.trim().split('.')
  return BigInt(whole) * 100n + BigInt(fraction.padEnd(2, '0'))
}
const display = (value: bigint) => {
  const sign = value < 0n ? '-' : ''
  const absolute = value < 0n ? -value : value
  return sign + String(absolute / 100n) + '.' + String(absolute % 100n).padStart(2, '0')
}
export const useFreightForm = (allowed: () => boolean, saved: () => void) => {
  const visible = ref(false), saving = ref(false), error = ref('')
  const uploading = ref(false)
  const uploadFailure = ref('')
  type AllocationFormRow = { key: number; projectId?: string; allocatedAmount: string; taxRate: string }
  const form = reactive({ occurDate: '', direction: 'INBOUND', attachmentUrls: [] as string[], allocations: [] as AllocationFormRow[] })
  let nextAllocationKey = 0
  const newAllocation = (): AllocationFormRow => ({ key: nextAllocationKey++, allocatedAmount: '', taxRate: '0' })
  const addAllocation = () => form.allocations.push(newAllocation())
  const requestId = ref('')
  const effectiveTotal = computed(() => {
    if (form.allocations.some(item => !validGrossAmount(item.allocatedAmount) || taxRateError(item.taxRate))) return '—'
    const total = sumEffectiveAmounts(form.allocations.map(item =>
      calculateNetAmount(item.allocatedAmount, item.taxRate) ?? item.allocatedAmount
    ))
    return formatTaxMoney(total, 2, true)
  })
  const open = () => {
    if (saving.value || uploading.value) return
    error.value = ''
    uploadFailure.value = ''
    if (!allowed()) { error.value = '运费录入失败：没有操作权限'; return }
    Object.assign(form, { occurDate: '', direction: 'INBOUND', attachmentUrls: [], allocations: [newAllocation()] })
    requestId.value = crypto.randomUUID()
    visible.value = true
  }
  const save = async () => {
    if (saving.value) return
    error.value = ''
    if (!allowed()) { error.value = '运费提交失败：没有操作权限'; return }
    if (uploading.value) { error.value = '运费提交失败：请等待附件上传完成'; return }
    if (uploadFailure.value) { error.value = '运费提交失败：请处理上传失败的附件'; return }
    let totalAmount = ''
    try {
      if (!/^\d{4}-\d{2}-\d{2}$/.test(form.occurDate) || !Number.isFinite(Date.parse(form.occurDate))
          || new Date(form.occurDate).toISOString().slice(0, 10) !== form.occurDate) throw new Error('请选择有效的发生日期')
      if (!['INBOUND', 'OUTBOUND'].includes(form.direction)) throw new Error('请选择回厂或出厂')
      if (form.attachmentUrls.some(url => !url.trim())) throw new Error('凭据附件地址无效，请重新上传')
      if (!form.allocations.length || form.allocations.some(item => !item.projectId)) throw new Error('请选择每一行的项目')
      if (new Set(form.allocations.map(item => String(item.projectId))).size !== form.allocations.length) throw new Error('同一项目不能重复分配')
      const sum = form.allocations.reduce((value, item, index) => {
        const taxError = taxRateError(item.taxRate)
        if (taxError) throw new Error(`第 ${index + 1} 行${taxError}`)
        return value + cents(item.allocatedAmount)
      }, 0n)
      totalAmount = display(sum)
      if (!validGrossAmount(totalAmount)) throw new Error('项目分配金额合计最多16位整数和2位小数')
    } catch (cause) { error.value = '运费提交失败：' + (cause as Error).message; return }
    saving.value = true
    const payload = {
      ...form,
      requestId: requestId.value,
      attachmentUrls: [...form.attachmentUrls],
      allocations: form.allocations.map(item => ({
        projectId: String(item.projectId),
        allocatedAmount: item.allocatedAmount.trim(),
        taxRate: item.taxRate.trim() || '0'
      })),
      totalAmount
    }
    try {
      const id = await FreightApi.create(payload)
      if (id == null || id === '') throw new Error('运费未返回记录编号')
      visible.value = false
      saved()
    } catch {
      error.value = '运费提交未完成：请核对网络或接口提示后重试，当前输入已保留'
    } finally { saving.value = false }
  }
  return { visible, saving, error, uploading, uploadFailure, requestId, form, effectiveTotal, addAllocation, open, save }
}
