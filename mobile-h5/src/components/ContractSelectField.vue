<template>
  <section class="contract-select-field" :class="attrs.class" :style="attrs.style">
    <van-field
      v-bind="fieldAttrs"
      :label="label"
      :model-value="selectedLabel"
      :placeholder="placeholder"
      :required="required"
      :disabled="disabled"
      readonly
      is-link
      @click="openPicker"
    >
      <template v-if="clearable && normalizedValue" #button>
        <van-button plain size="small" @click.stop="clearSelection">清除</van-button>
      </template>
    </van-field>

    <van-popup v-model:show="pickerVisible" class="contract-select-popup" position="bottom" teleport="body" round>
      <header class="contract-select-popup__header">
        <strong>选择目标合同</strong>
        <button type="button" @click="pickerVisible = false">关闭</button>
      </header>
      <van-search
        v-model="keyword"
        autofocus
        placeholder="输入合同编号检索"
        @update:model-value="scheduleSearch"
      />
      <div class="contract-select-popup__body">
        <van-loading v-if="loading && !options.length" vertical>正在加载合同</van-loading>
        <div v-else-if="loadError && !options.length" class="contract-select-popup__state" role="alert">
          <p>合同加载失败</p>
          <van-button plain size="small" type="primary" @click="loadContracts(true)">重新加载</van-button>
        </div>
        <van-empty v-else-if="!options.length" description="没有找到可转移的有效合同" />
        <template v-else>
          <van-cell-group inset>
            <van-cell
              v-for="item in options"
              :key="item.id"
              clickable
              :title="item.contractNo"
              :label="`已关联 ${item.projectIds.length} 个订单`"
              @click="selectContract(item)"
            />
          </van-cell-group>
          <div v-if="loadError" class="contract-select-popup__state" role="alert">
            <p>更多合同加载失败</p>
            <van-button plain size="small" type="primary" @click="loadContracts(false)">重新加载</van-button>
          </div>
          <van-button
            v-else-if="hasMore"
            block
            plain
            class="contract-select-popup__more"
            :loading="loading"
            @click="loadContracts(false)"
          >加载更多</van-button>
        </template>
      </div>
    </van-popup>
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, useAttrs, watch } from 'vue'

import { getContract, getContractPage, type Contract } from '@/api/mobileContract'

defineOptions({ name: 'ContractSelectField', inheritAttrs: false })

const props = withDefaults(defineProps<{
  modelValue?: string | null
  excludeId?: string | null
  label?: string
  placeholder?: string
  required?: boolean
  disabled?: boolean
  clearable?: boolean
}>(), {
  modelValue: undefined,
  excludeId: undefined,
  label: '目标合同',
  placeholder: '请选择或检索有效合同',
  required: false,
  disabled: false,
  clearable: true
})

const emit = defineEmits<{
  'update:modelValue': [value: string]
  change: [value: string]
}>()

const attrs = useAttrs()
const fieldAttrs = computed(() => {
  const { class: _className, style: _style, ...rest } = attrs
  return rest
})

const PAGE_SIZE = 20
const pickerVisible = ref(false)
const keyword = ref('')
const options = ref<Contract[]>([])
const selectedContract = ref<Contract>()
const pageNo = ref(0)
const total = ref(0)
const loading = ref(false)
const loadError = ref(false)
let searchTimer: ReturnType<typeof setTimeout> | undefined
let requestSequence = 0

const normalizedValue = computed(() => String(props.modelValue ?? '').trim())
const excludedId = computed(() => String(props.excludeId ?? '').trim())
const selectedLabel = computed(() => selectedContract.value
  ? selectedContract.value.contractNo
  : normalizedValue.value ? '正在读取合同编号' : '')
const hasMore = computed(() => pageNo.value * PAGE_SIZE < total.value)

const mergeContracts = (current: Contract[], incoming: Contract[]) => {
  const merged = new Map<string, Contract>()
  current.concat(incoming).forEach((item) => {
    if (item.id !== excludedId.value) merged.set(item.id, item)
  })
  return [...merged.values()]
}

const loadContracts = async (reset: boolean) => {
  if (loading.value && !reset) return
  const sequence = ++requestSequence
  const nextPage = reset ? 1 : pageNo.value + 1
  loading.value = true
  loadError.value = false
  try {
    const result = await getContractPage({
      pageNo: nextPage,
      pageSize: PAGE_SIZE,
      status: 'active',
      ...(keyword.value.trim() ? { contractNo: keyword.value.trim() } : {})
    })
    if (sequence !== requestSequence) return
    const items = result.list ?? result.records ?? []
    options.value = mergeContracts(reset ? [] : options.value, items)
    pageNo.value = nextPage
    total.value = result.total ?? 0
  } catch {
    if (sequence === requestSequence) loadError.value = true
  } finally {
    if (sequence === requestSequence) loading.value = false
  }
}

const scheduleSearch = () => {
  if (searchTimer) clearTimeout(searchTimer)
  searchTimer = setTimeout(() => void loadContracts(true), 250)
}

const hydrateSelectedContract = async (id: string) => {
  if (!id) {
    selectedContract.value = undefined
    return
  }
  if (selectedContract.value?.id === id) return
  try {
    const item = await getContract(id)
    if (normalizedValue.value === id) selectedContract.value = item
  } catch {
    if (normalizedValue.value === id) selectedContract.value = undefined
  }
}

const openPicker = () => {
  if (props.disabled) return
  pickerVisible.value = true
  keyword.value = ''
  void loadContracts(true)
}

const selectContract = (item: Contract) => {
  selectedContract.value = item
  emit('update:modelValue', item.id)
  emit('change', item.id)
  pickerVisible.value = false
}

const clearSelection = () => {
  selectedContract.value = undefined
  emit('update:modelValue', '')
  emit('change', '')
}

watch(normalizedValue, (id) => void hydrateSelectedContract(id), { immediate: true })
watch(excludedId, (id) => {
  options.value = options.value.filter((item) => item.id !== id)
  if (normalizedValue.value === id) clearSelection()
})
onBeforeUnmount(() => {
  if (searchTimer) clearTimeout(searchTimer)
})
</script>

<style scoped>
.contract-select-popup {
  height: min(72vh, 620px);
  overflow: hidden;
}

.contract-select-popup__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 18px 16px 8px;
  color: var(--ui-text, #102a4c);
}

.contract-select-popup__header button {
  border: 0;
  color: var(--ui-blue-600, #2878e8);
  background: transparent;
  font: inherit;
}

.contract-select-popup__body {
  height: calc(100% - 112px);
  overflow-y: auto;
  padding: 8px 0 24px;
}

.contract-select-popup__state {
  display: grid;
  place-items: center;
  gap: 10px;
  padding: 28px 16px;
  color: var(--ui-text-secondary, #60738d);
}

.contract-select-popup__more {
  width: calc(100% - 32px);
  margin: 14px 16px 0;
}

@media (prefers-reduced-motion: reduce) {
  .contract-select-popup :deep(*) {
    animation-duration: 0.01ms !important;
    transition-duration: 0.01ms !important;
  }
}
</style>
