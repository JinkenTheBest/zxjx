import { computed, reactive, ref, toRaw, watch } from 'vue'
import { getMaterialWarehouseOptions, getMaterialWarehouseStock, warehouseFailure, type MaterialWarehouseOption } from '@/api/warehouse'
import { normalizeLongId } from '@/domain/longId'
import { requisitionStockError } from '@/domain/materialRequisition'

export interface MaterialWarehouseLine { materialId: string; warehouseId: string; qty: string }
interface WarehouseStockState {
  loading: boolean
  error: string
  availableStock: string | number | null
  unit: string
  signature: string
  request: number
}

// 管理领料选仓和当前库存核验；实际扣减与成本仍由后端审批执行。
export function useMaterialWarehouses(rows: () => MaterialWarehouseLine[], allowed: () => boolean) {
  const options = ref<MaterialWarehouseOption[]>([]), loading = ref(false), loaded = ref(false), error = ref('')
  const pickerOptions = computed(() => options.value.map((item) => ({ label: item.name, value: item.id })))
  const states = new Map<MaterialWarehouseLine, WarehouseStockState>()
  let generation = 0, disposed = false
  const signature = (row: MaterialWarehouseLine) => `${row.warehouseId}|${row.materialId}`
  const stockFor = (row: MaterialWarehouseLine): WarehouseStockState => {
    const key = toRaw(row)
    if (!states.has(key)) states.set(key, reactive({ loading: false, error: '', availableStock: null, unit: '', signature: '', request: 0 }))
    return states.get(key)!
  }
  const clearState = (state: WarehouseStockState) => {
    state.request++; state.loading = false; state.availableStock = null; state.unit = ''; state.error = ''; state.signature = ''
  }
  const live = (row: MaterialWarehouseLine) => rows().some((item) => toRaw(item) === toRaw(row))
  const warehouseError = (row: MaterialWarehouseLine, index: number) => {
    if (!normalizeLongId(row.warehouseId)) return `领料申请第 ${index + 1} 行：请选择仓库`
    if (loaded.value && !options.value.some((item) => item.id === row.warehouseId && item.status === 0)) {
      return `领料申请第 ${index + 1} 行：原仓库不可用，请重新选择`
    }
    return ''
  }
  const refreshStock = async (row: MaterialWarehouseLine) => {
    if (disposed || !live(row)) return
    const state = stockFor(row)
    clearState(state); state.signature = signature(row)
    if (!allowed() || !loaded.value) return
    const index = rows().findIndex((item) => toRaw(item) === toRaw(row))
    if (row.warehouseId && warehouseError(row, index)) { state.error = warehouseError(row, index); return }
    if (!normalizeLongId(row.warehouseId) || !normalizeLongId(row.materialId)) return
    const request = ++state.request, currentGeneration = generation, currentSignature = signature(row)
    const current = () => !disposed && currentGeneration === generation && request === state.request && live(row) && currentSignature === signature(row)
    state.loading = true
    try {
      const result = await getMaterialWarehouseStock(row.warehouseId, row.materialId)
      if (!current()) return
      if (!allowed()) { clearState(state); return }
      state.availableStock = result.availableStock; state.unit = result.unit
    } catch (cause) {
      if (current()) {
        if (!allowed()) clearState(state)
        else state.error = warehouseFailure(cause, `领料申请第 ${index + 1} 行库存读取`)
      }
    } finally { if (current()) state.loading = false }
  }
  const loadWarehouses = async () => {
    if (disposed) return
    const current = ++generation
    options.value = []; loaded.value = false; error.value = ''
    states.forEach(clearState)
    if (!allowed()) { loading.value = false; error.value = '领料仓库读取：当前账号没有领料操作权限'; return }
    loading.value = true
    try {
      const result = await getMaterialWarehouseOptions()
      if (disposed || current !== generation) return
      if (!allowed()) { error.value = '领料仓库读取：当前账号没有领料操作权限'; return }
      options.value = result; loaded.value = true
      rows().forEach((row) => { void refreshStock(row) })
    } catch (cause) {
      if (!disposed && current === generation) error.value = !allowed()
        ? '领料仓库读取：当前账号没有领料操作权限' : warehouseFailure(cause, '领料仓库读取')
    } finally { if (!disposed && current === generation) loading.value = false }
  }
  const validate = () => {
    if (!allowed()) return '领料申请保存：当前账号没有领料操作权限'
    if (loading.value || !loaded.value) return '领料申请保存：仓库选项尚未读取成功，请重试'
    for (const [index, row] of rows().entries()) {
      const message = warehouseError(row, index)
      if (message) return message
    }
    return requisitionStockError(rows(), stockFor)
  }
  const stop = watch(() => [allowed(), rows().map((row) => [row, row.warehouseId, row.materialId])], () => {
    if (disposed) return
    if (!allowed()) {
      generation++; options.value = []; loaded.value = false; loading.value = false
      states.forEach(clearState)
      return
    }
    for (const [key, state] of states) {
      if (!live(key)) { clearState(state); states.delete(key) }
    }
    rows().forEach((row) => {
      if (stockFor(row).signature !== signature(row)) void refreshStock(row)
    })
  })
  const dispose = () => {
    disposed = true; generation++; stop(); states.forEach(clearState); states.clear()
  }
  return { options, pickerOptions, loading, loaded, error, stockFor, warehouseError, refreshStock, loadWarehouses, validate, dispose }
}
