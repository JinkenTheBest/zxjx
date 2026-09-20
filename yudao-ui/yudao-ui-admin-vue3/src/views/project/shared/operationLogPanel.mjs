export const createOperationLogPanelState = () => ({
  pageNo: 1,
  pageSize: 20,
  total: 0,
  logs: [],
  loading: false,
  errorMessage: ''
})

export const createOperationLogPanelController = ({ state, getPage, getProjectPage, getContractPage }) => {
  let latestRequestId = 0

  const load = async (context) => {
    const requestId = ++latestRequestId
    state.loading = true
    state.errorMessage = ''
    try {
      const scope = context.type || 'object'
      const loadPage = scope === 'project' ? getProjectPage : scope === 'contract' ? getContractPage : getPage
      const { type, ...scopeParams } = context
      const result = await loadPage({
        pageNo: state.pageNo,
        pageSize: state.pageSize,
        ...scopeParams
      })
      if (requestId !== latestRequestId) return false
      state.logs = result.list
      state.total = result.total
      return true
    } catch {
      if (requestId !== latestRequestId) return false
      state.errorMessage = '操作日志加载失败，请重试'
      return false
    } finally {
      if (requestId === latestRequestId) state.loading = false
    }
  }

  return { load }
}
