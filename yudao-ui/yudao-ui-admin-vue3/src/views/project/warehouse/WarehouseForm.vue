<template>
  <Dialog v-model="visible" :title="warehouseId ? '编辑仓库' : '新增仓库'" width="min(520px, calc(100vw - 32px))" @close="close">
    <div class="warehouse-form-intro">
      <span>WAREHOUSE PROFILE</span><h3>仓库基本信息</h3>
      <p>填写便于出入库时识别的仓库名称。</p>
    </div>
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon class="mb-16px" />
    <el-form v-loading="loading" class="warehouse-form-section" :model="form" label-width="90px" :disabled="loading || saving || !ready" @submit.prevent="submitForm">
      <el-form-item label="仓库名称" required>
        <el-input v-model="form.name" maxlength="200" show-word-limit placeholder="请输入仓库名称" />
      </el-form-item>
      <el-form-item label="单价必填">
        <el-switch v-model="form.initialPriceRequired" />
        <span class="warehouse-price-note">开启后，首次库存初始化必须填写单价；成品库可关闭。</span>
      </el-form-item>
      <el-form-item v-if="warehouseId && ready" label="仓库状态">
        <el-tag :type="status === 0 ? 'success' : 'info'">{{ status === 0 ? '可用' : status === 1 ? '停用' : '未知状态' }}</el-tag>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button :disabled="saving" @click="close">取消</el-button>
      <el-button v-if="checkPermi([warehouseId ? 'project:warehouse:update' : 'project:warehouse:create'])" type="primary" :loading="saving" :disabled="loading || !ready" @click="submitForm">保存</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { ProjectWarehouseApi } from '@/api/project/warehouse'
import { checkPermi } from '@/utils/permission'
import { warehouseError } from './warehouseError'

const emit = defineEmits(['success'])
const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const ready = ref(false)
const error = ref('')
const warehouseId = ref<string>()
const status = ref<number>()
const form = reactive({ name: '', initialPriceRequired: true })
let generation = 0

const close = () => {
  generation++
  visible.value = false
  ready.value = false
  loading.value = false
  saving.value = false
}
const open = async (id?: string) => {
  const current = ++generation
  warehouseId.value = id
  visible.value = true
  error.value = ''
  loading.value = false
  saving.value = false
  ready.value = false
  status.value = undefined
  form.name = ''
  form.initialPriceRequired = true
  if (!checkPermi([id ? 'project:warehouse:update' : 'project:warehouse:create'])) {
    error.value = '仓库表单加载失败：没有操作权限'
    return
  }
  if (!id) { ready.value = true; return }
  if (!checkPermi(['project:warehouse:query'])) {
    error.value = '仓库编辑加载失败：没有查看权限'
    return
  }
  loading.value = true
  try {
    const data = await ProjectWarehouseApi.getWarehouse(id)
    if (current !== generation) return
    form.name = data.name
    form.initialPriceRequired = data.initialPriceRequired !== false
    status.value = data.status
    ready.value = true
  } catch (cause) {
    if (current === generation) error.value = warehouseError('仓库编辑加载失败', cause)
  } finally {
    if (current === generation) loading.value = false
  }
}
const submitForm = async () => {
  if (saving.value || loading.value || !ready.value) return
  if (!checkPermi([warehouseId.value ? 'project:warehouse:update' : 'project:warehouse:create'])) {
    error.value = '仓库保存失败：没有操作权限'
    return
  }
  const name = form.name.trim()
  if (!name || name.length > 200) {
    error.value = !name ? '仓库保存失败：请填写仓库名称' : '仓库保存失败：仓库名称不能超过200个字符'
    return
  }
  const current = generation
  saving.value = true
  error.value = ''
  try {
    if (warehouseId.value) {
      const result = await ProjectWarehouseApi.updateWarehouse({ id: warehouseId.value, name, initialPriceRequired: form.initialPriceRequired })
      if (result !== true) throw new Error('未确认保存结果')
    } else {
      const id = await ProjectWarehouseApi.createWarehouse({ name, initialPriceRequired: form.initialPriceRequired })
      const validId = typeof id === 'string' ? /^[1-9]\d*$/.test(id) : Number.isSafeInteger(id) && id > 0
      if (!validId) throw new Error('未确认保存结果')
    }
    if (current !== generation) return
    message.success('仓库保存成功')
    close()
    emit('success')
  } catch (cause) {
    if (current === generation) error.value = warehouseError('仓库保存失败', cause)
  } finally {
    if (current === generation) saving.value = false
  }
}
defineExpose({ open })
</script>

<style scoped lang="scss">
.warehouse-form-intro { margin-bottom: 16px; padding: 4px 2px 14px; border-bottom: 1px solid var(--ui-border); }
.warehouse-form-intro span { color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: 0.14em; }
.warehouse-form-intro h3 { margin: 6px 0; color: var(--ui-navy-900); font-size: 17px; }
.warehouse-form-intro p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; line-height: 1.7; }
.warehouse-form-section { padding: 20px 16px 4px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.warehouse-price-note { margin-left: 12px; color: var(--ui-text-secondary); font-size: 12px; line-height: 1.6; }
</style>
