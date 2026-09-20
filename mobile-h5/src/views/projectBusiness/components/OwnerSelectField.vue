<template>
  <van-field
    :label="label"
    :model-value="selectedLabel"
    readonly
    is-link
    placeholder="请选择"
    @click="open"
  />
  <van-popup v-model:show="visible" position="bottom" round style="height: 70vh">
    <van-nav-bar :title="label" right-text="关闭" @click-right="visible = false" />
    <van-search v-model="keyword" placeholder="搜索名称" />
    <van-loading v-if="loading" vertical>正在加载</van-loading>
    <van-cell v-else-if="error" :title="error" value="重试" @click="load" />
    <template v-else>
      <van-cell title="清除选择" @click="select('')" />
      <van-cell
        v-for="item in filtered"
        :key="item.id"
        :title="item.nickname || item.name || item.username"
        clickable
        @click="select(String(item.id))"
      />
      <van-empty v-if="!filtered.length" description="暂无匹配项" />
    </template>
  </van-popup>
</template>
<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { request } from '@/utils/request'
const props = defineProps<{
  modelValue?: string
  kind: 'user' | 'dept'
  label: string
  disabled?: boolean
}>()
const emit = defineEmits<{ 'update:modelValue': [string] }>()
interface Option {
  id: string
  nickname?: string
  name?: string
  username?: string
}
const items = ref<Option[]>([]),
  visible = ref(false),
  keyword = ref(''),
  loading = ref(false),
  error = ref('')
const filtered = computed(() =>
  items.value.filter((i) => (i.nickname || i.name || i.username || '').includes(keyword.value))
)
const selectedLabel = computed(() => {
  const item = items.value.find((i) => String(i.id) === String(props.modelValue))
  return item ? item.nickname || item.name || item.username : props.modelValue ? '名称待加载' : ''
})
async function load() {
  loading.value = true
  error.value = ''
  try {
    items.value = await request.get<Option[]>({
      url: `/system/${props.kind}/simple-list`
    })
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    loading.value = false
  }
}
function open() {
  if (props.disabled) return
  visible.value = true
  keyword.value = ''
  void load()
}
function select(id: string) {
  emit('update:modelValue', id)
  visible.value = false
}
watch(
  () => props.modelValue,
  (value) => {
    if (value && !items.value.length) void load()
  },
  { immediate: true }
)
</script>
