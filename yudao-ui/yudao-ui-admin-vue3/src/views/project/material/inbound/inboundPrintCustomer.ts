import { ref } from 'vue'
import { ProjectBaseApi } from '@/api/project/base'

export const useInboundPrintCustomer = () => {
  const printCustomerName = ref('-')
  const printCustomerState = ref<'ready' | 'loading' | 'failed'>('ready')
  let sequence = 0

  const clearPrintCustomer = () => {
    sequence++
    printCustomerName.value = '-'
    printCustomerState.value = 'ready'
  }

  const loadPrintCustomer = async (projectId?: string | null) => {
    clearPrintCustomer()
    if (!projectId) return
    const requestId = sequence
    printCustomerState.value = 'loading'
    try {
      const { list } = await ProjectBaseApi.getProjectPage({ id: projectId, pageNo: 1, pageSize: 1 })
      if (requestId !== sequence) return
      const project = list.find(({ id }) => String(id) === projectId)
      printCustomerName.value = project?.customerName?.trim() || '-'
      printCustomerState.value = 'ready'
    } catch (error) {
      if (requestId !== sequence) return
      console.error('入库单打印客户名称加载失败', error)
      printCustomerState.value = 'failed'
    }
  }

  return { printCustomerName, printCustomerState, loadPrintCustomer, clearPrintCustomer }
}
