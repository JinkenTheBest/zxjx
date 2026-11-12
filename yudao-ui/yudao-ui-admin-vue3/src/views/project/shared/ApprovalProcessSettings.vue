<template>
  <el-dialog
    v-model="visible"
    :title="`${props.objectName}审批流程设置`"
    width="min(560px, calc(100vw - 32px))"
    append-to-body
    :close-on-click-modal="false"
    :close-on-press-escape="!saving"
    :show-close="!saving"
    @closed="invalidateLoad"
  >
    <div v-loading="loading" class="process-settings">
      <p>选择{{ props.objectName }}使用的审批流程，保存后新提交的申请自动使用，已在审批中的单据不变。</p>
      <p v-if="props.objectCode === 'project_stock_cost_adjustment'">
        成本调整流程须包含仓库核对、财务审核两个业务节点；价格依据变化时回到仓库重新核对，拒绝则结束申请。请先在流程模型中配置并发布对应流程。
      </p>
      <p v-if="props.objectCode === 'project_plan_approval'">
        采购节点按节点办理人员的采购权限识别；缺少采购权限节点的流程不允许保存。
        请在流程中配置具备采购角色的办理人员，采购节点未完成定价时不允许通过。
      </p>
      <el-alert
        v-if="errorMessage"
        :title="errorMessage"
        type="error"
        :closable="false"
        show-icon
      />
      <el-button v-if="!loaded && !loading" class="mt-12px" @click="load">重新加载</el-button>
      <template v-if="loaded">
        <el-alert
          v-if="bindingUnavailable"
          class="mb-16px"
          title="原绑定流程已停用或未发布，请重新选择。"
          type="warning"
          :closable="false"
        />
        <el-form label-position="top" @submit.prevent="save">
          <el-form-item label="审批流程" required>
            <el-select
              v-model="selectedKey"
              filterable
              placeholder="请选择审批流程"
              :disabled="saving"
              class="w-full"
              no-data-text="暂无已发布且启用的流程"
            >
              <el-option
                v-for="option in options"
                :key="option.key"
                :label="option.name"
                :value="option.key"
              />
            </el-select>
          </el-form-item>
        </el-form>
        <p v-if="!options.length">请先在 BPM 中发布并启用流程，再重新打开此设置。</p>
        <p v-if="!canSave" role="status">当前账号没有保存流程设置的权限，请联系管理员配置。</p>
      </template>
    </div>
    <template #footer>
      <el-button :disabled="saving" @click="visible = false">取消</el-button>
      <el-button
        type="primary"
        :loading="saving"
        :disabled="loading || !loaded || !selectedKey || !canSave"
        @click="save"
        >保存设置</el-button
      >
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { getSimpleProcessDefinitionList } from '@/api/bpm/definition'
import {
  getApplicationProcessConfig,
  saveApplicationProcessConfig,
  type ApplicationProcessConfig
} from '@/api/project/applicationProcess'
import { checkPermi } from '@/utils/permission'

interface ProcessOption {
  key: string
  name: string
}
const props = defineProps<{
  objectCode: string
  objectName: string
}>()
const emit = defineEmits<{ saved: [] }>()
const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const loaded = ref(false)
const saving = ref(false)
const errorMessage = ref('')
const selectedKey = ref('')
const options = ref<ProcessOption[]>([])
const config = ref<ApplicationProcessConfig>()
let loadVersion = 0

const canSave = computed(() =>
  checkPermi([config.value?.id != null ? 'project:object-def:update' : 'project:object-def:create'])
)
const bindingUnavailable = computed(
  () =>
    !!config.value?.defaultProcessKey &&
    !options.value.some((option) => option.key === config.value?.defaultProcessKey)
)
const errorText = (error: unknown, fallback: string) =>
  error instanceof Error ? error.message : typeof error === 'string' && error ? error : fallback
const invalidateLoad = () => {
  loadVersion += 1
}

const load = async () => {
  const version = ++loadVersion
  loading.value = true
  loaded.value = false
  errorMessage.value = ''
  try {
    const [current, definitions] = await Promise.all([
      getApplicationProcessConfig(props.objectCode),
      getSimpleProcessDefinitionList() as Promise<ProcessOption[]>
    ])
    if (version !== loadVersion) return
    config.value = current
    options.value = Array.from(new Map(definitions.map((item) => [item.key, item])).values())
    const currentKey = current?.defaultProcessKey || (props.objectCode === 'project_general_plan_approval' ? '' : props.objectCode)
    selectedKey.value = options.value.some((item) => item.key === currentKey) ? currentKey : ''
    loaded.value = true
  } catch (error) {
    if (version === loadVersion)
      errorMessage.value = errorText(error, '审批流程设置加载失败，请重试')
  } finally {
    if (version === loadVersion) loading.value = false
  }
}

const open = async () => {
  if (saving.value) return
  visible.value = true
  selectedKey.value = ''
  config.value = undefined
  await load()
}

const save = async () => {
  if (saving.value || loading.value || !loaded.value || !canSave.value) return
  if (!options.value.some((item) => item.key === selectedKey.value)) return
  saving.value = true
  errorMessage.value = ''
  try {
    const current = await getApplicationProcessConfig(props.objectCode)
    config.value = current
    if (!canSave.value) throw new Error('当前账号没有保存流程设置的权限')
    await saveApplicationProcessConfig({
      ...(current || {
        objectCode: props.objectCode,
        objectName: props.objectName,
        tableName: props.objectCode === 'project_general_plan_approval' ? 'project_plan_approval' : props.objectCode,
        objectType: 1,
        status: 0
      }),
      enableProcess: true,
      defaultProcessKey: selectedKey.value
    })
    visible.value = false
    message.success('审批流程设置已保存')
    emit('saved')
  } catch (error) {
    errorMessage.value = errorText(error, '审批流程设置保存失败，已保留所选流程，请重试')
  } finally {
    saving.value = false
  }
}

defineExpose({ open })
</script>

<style scoped>
.process-settings {
  min-height: 140px;
}
.process-settings p {
  margin: 0 0 18px;
  color: var(--el-text-color-secondary);
  font-size: 14px;
  line-height: 1.7;
}
.process-settings .el-alert {
  margin-bottom: 16px;
}
</style>
