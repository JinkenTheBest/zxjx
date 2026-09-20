<template>
  <van-field
    :label="label"
    :model-value="display"
    :placeholder="`请选择${label}`"
    readonly
    is-link
    :disabled="disabled"
    @click="open"
  />
  <van-popup
    v-model:show="visible"
    position="bottom"
    round
    class="outsourcing-popup"
  >
    <header>
      <h2>选择{{ label }}</h2>
      <van-button size="small" @click="visible = false">关闭</van-button>
    </header>
    <van-search
      v-model="keyword"
      placeholder="输入名称或单号"
      @search="search"
    />
    <van-button size="small" @click="search">搜索</van-button>
    <p v-if="error" role="alert" class="outsourcing-error">
      {{ error }}
      <van-button size="small" @click="fetchPage">重试</van-button>
    </p>
    <van-loading v-if="busy" />
    <van-cell
      v-for="option in options"
      :key="option.id"
      :title="option.label"
      :clickable="!option.disabled"
      :aria-disabled="option.disabled || undefined"
      :style="option.disabled ? { opacity: 0.5 } : undefined"
      @click="choose(option)"
    />
    <van-empty
      v-if="!busy && !error && !options.length"
      description="暂无可选记录"
    />
    <van-button
      v-if="options.length < total && !error"
      block
      :loading="busy"
      @click="more"
    >
      加载更多
    </van-button>
  </van-popup>
</template>
<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { failure } from './useOutsourcingRegister'
export interface OutsourcingOption {
  id: string
  label: string
  disabled?: boolean
}
const props = defineProps<{
  modelValue?: string
  label: string
  selectedLabel?: string
  disabled?: boolean
  load: (
    page: number,
    keyword: string,
  ) => Promise<{ list: OutsourcingOption[]; total: number }>
}>()
const emit = defineEmits<{
  'update:modelValue': [value: string]
  change: [option: OutsourcingOption]
}>()
const visible = ref(false),
  keyword = ref(''),
  options = ref<OutsourcingOption[]>([]),
  total = ref(0),
  busy = ref(false),
  error = ref(''),
  chosen = ref<OutsourcingOption>()
let page = 1,
  generation = 0
const display = computed(
  () =>
    options.value.find((x) => String(x.id) === String(props.modelValue))
      ?.label ||
    (String(chosen.value?.id) === String(props.modelValue)
      ? chosen.value?.label
      : '') ||
    props.selectedLabel ||
    (props.modelValue ? '已选择（点击查看或更换）' : ''),
)
async function fetchPage() {
  const token = ++generation
  busy.value = true
  error.value = ''
  try {
    const data = await props.load(page, keyword.value.trim())
    if (token !== generation) return
    options.value = page === 1 ? data.list : [...options.value, ...data.list]
    total.value = data.total
  } catch (e) {
    if (token === generation) error.value = failure(e)
  } finally {
    if (token === generation) busy.value = false
  }
}
function search() {
  page = 1
  void fetchPage()
}
function open() {
  if (props.disabled) return
  visible.value = true
  search()
}
function more() {
  if (busy.value) return
  page++
  void fetchPage()
}
function choose(option: OutsourcingOption) {
  if (option.disabled) return
  chosen.value = option
  emit('update:modelValue', String(option.id))
  emit('change', option)
  visible.value = false
}
watch(
  () => props.modelValue,
  () => {
    if (!props.modelValue) chosen.value = undefined
  },
)
</script>
