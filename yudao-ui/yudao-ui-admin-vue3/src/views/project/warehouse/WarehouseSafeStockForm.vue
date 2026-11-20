<template>
  <el-dialog
    :model-value="visible"
    title="设置安全库存"
    width="min(440px, calc(100vw - 32px))"
    append-to-body
    :close-on-click-modal="false"
    :close-on-press-escape="!saving"
    :show-close="!saving"
    @update:model-value="close"
  >
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon class="mb-16px" />
    <el-form v-if="selected" label-position="top" :disabled="saving" @submit.prevent="submitForm">
      <p class="mb-16px mt-0">
        <strong>{{ selected.materialName }}</strong>
        <span v-if="selected.materialCode" class="ml-8px">{{ selected.materialCode }}</span>
      </p>
      <el-form-item label="安全库存" required>
        <el-input v-model="safeStock" inputmode="numeric" maxlength="32" placeholder="请输入非负整数">
          <template v-if="selected.unit" #append>{{ selected.unit }}</template>
        </el-input>
      </el-form-item>
      <p class="mb-0 text-13px" style="color: var(--el-text-color-secondary)">
        该物料在各仓共用此阈值，设为 0 时关闭库存预警。
      </p>
    </el-form>
    <template #footer>
      <el-button :disabled="saving" @click="close">取消</el-button>
      <el-button type="primary" :loading="saving" :disabled="!selected" @click="submitForm">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ProjectMaterialApi } from '@/api/project/material'
import { normalizeWarehouseId } from '@/api/project/warehouse'
import type { ProjectWarehouseStockVO } from '@/api/project/warehouse/stock'
import { getBusinessErrorMessage } from '@/config/axios/businessError.mjs'
import { checkPermi } from '@/utils/permission'

const props = defineProps<{ warehouseId: string }>()
const emit = defineEmits<{ success: [warehouseId: string] }>()
const message = useMessage()
const visible = ref(false)
const selected = ref<ProjectWarehouseStockVO>()
const safeStock = ref('')
const error = ref('')
const saving = ref(false)
let generation = 0

const close = () => {
  generation++
  visible.value = false
  selected.value = undefined
  safeStock.value = ''
  error.value = ''
  saving.value = false
}
const open = (row: ProjectWarehouseStockVO) => {
  if (saving.value || !checkPermi(['project:material:update'])) return
  close()
  visible.value = true
  if (row.warehouseId !== props.warehouseId || !normalizeWarehouseId(row.materialId)) {
    error.value = '安全库存设置失败：物料标识无效或不属于本仓，请刷新后重试'
    return
  }
  selected.value = row
  safeStock.value = row.safeStock == null ? '' : String(row.safeStock).replace(/\.0+$/, '')
}

const submitForm = async () => {
  const row = selected.value
  if (!visible.value || saving.value || !row || row.warehouseId !== props.warehouseId) return
  if (!checkPermi(['project:material:update'])) {
    error.value = '安全库存设置失败：没有物料修改权限'
    return
  }
  const value = safeStock.value.trim()
  if (!/^\d{1,14}$/.test(value)) {
    error.value = '安全库存须为非负整数，最多 14 位'
    return
  }

  error.value = ''
  saving.value = true
  const current = generation
  const isCurrent = () => current === generation && visible.value && row.warehouseId === props.warehouseId
  try {
    const updated = await ProjectMaterialApi.updateSafeStock(row.materialId, value)
    if (!isCurrent()) return
    if (updated !== true) throw new Error('安全库存设置未确认保存结果，请刷新核对后重试')
    close()
    message.success('安全库存已保存')
    emit('success', row.warehouseId)
  } catch (cause) {
    if (isCurrent()) {
      error.value = getBusinessErrorMessage(cause, '安全库存设置')
      console.error(error.value, cause)
    }
  } finally {
    if (current === generation) saving.value = false
  }
}

watch(() => props.warehouseId, close, { flush: 'sync' })
onBeforeUnmount(close)
defineExpose({ open })
</script>
