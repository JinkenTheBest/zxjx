import { ref, reactive, computed } from 'vue'
import { FreightApi } from '@/api/project/freight'

// 运费沿成本账本使用两位小数，整数分计算避免浮点误差。
const cents = (value: string): bigint => {
  if (!/^\d{1,16}(\.\d{1,2})?$/.test(value.trim())) throw new Error('金额必须非负且最多16位整数和2位小数')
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
  const form = reactive({ occurDate: '', direction: 'INBOUND', totalAmount: '', attachmentUrls: [] as string[], allocations: [] as { projectId?: string | number; allocatedAmount: string }[] })
  let requestId = ''
  const allocated = computed(() => {
    try { return display(form.allocations.reduce((sum, item) => sum + cents(item.allocatedAmount), 0n)) } catch { return '—' }
  })
  const remaining = computed(() => {
    try { return display(cents(form.totalAmount) - form.allocations.reduce((sum, item) => sum + cents(item.allocatedAmount), 0n)) } catch { return '—' }
  })
  const open = () => {
    if (saving.value || uploading.value) return
    error.value = ''
    if (!allowed()) { error.value = '运费录入失败：没有操作权限'; return }
    Object.assign(form, { occurDate: '', direction: 'INBOUND', totalAmount: '', attachmentUrls: [], allocations: [{ projectId: undefined, allocatedAmount: '' }] })
    requestId = crypto.randomUUID()
    visible.value = true
  }
  const save = async () => {
    if (saving.value) return
    error.value = ''
    if (!allowed()) { error.value = '运费提交失败：没有操作权限'; return }
    if (uploading.value) { error.value = '运费提交失败：请等待附件上传完成'; return }
    try {
      if (!/^\d{4}-\d{2}-\d{2}$/.test(form.occurDate) || !Number.isFinite(Date.parse(form.occurDate))
          || new Date(form.occurDate).toISOString().slice(0, 10) !== form.occurDate) throw new Error('请选择有效的发生日期')
      if (!['INBOUND', 'OUTBOUND'].includes(form.direction)) throw new Error('请选择回厂或出厂')
      if (!form.attachmentUrls.length || form.attachmentUrls.some(url => !url.trim())) throw new Error('请上传凭据附件')
      if (!form.allocations.length || form.allocations.some(item => !item.projectId)) throw new Error('请选择每一行的项目')
      if (new Set(form.allocations.map(item => String(item.projectId))).size !== form.allocations.length) throw new Error('同一项目不能重复分配')
      const total = cents(form.totalAmount)
      const sum = form.allocations.reduce((value, item) => value + cents(item.allocatedAmount), 0n)
      if (total !== sum) throw new Error('项目分配合计必须等于运费总额')
    } catch (cause) { error.value = '运费提交失败：' + (cause as Error).message; return }
    saving.value = true
    const payload = { ...form, requestId, attachmentUrls: [...form.attachmentUrls], allocations: form.allocations.map(item => ({ projectId: String(item.projectId), allocatedAmount: item.allocatedAmount.trim() })), totalAmount: form.totalAmount.trim() }
    try {
      const id = await FreightApi.create(payload)
      if (id == null || id === '') throw new Error('运费未返回记录编号')
      visible.value = false
      saved()
    } catch {
      error.value = '运费提交未完成：请核对网络或接口提示后重试，当前输入已保留'
    } finally { saving.value = false }
  }
  return { visible, saving, error, uploading, form, allocated, remaining, open, save }
}
