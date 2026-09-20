<template>
  <section>
    <label class="business-select">
      供应商
      <select v-model="selectedName">
        <option value="">请选择供应商（可不选）</option>
        <option v-if="modelValue && !options.some((item) => item.vendorName === modelValue)" :value="modelValue">
          {{ modelValue }}
        </option>
        <option v-for="item in options" :key="item.id" :value="item.vendorName">
          {{ item.vendorName }} · {{ item.vendorCode }}
        </option>
      </select>
    </label>
    <van-search v-model="keyword" placeholder="输入供应商名称" @search="search">
      <template #right-icon>
        <van-button native-type="button" size="small" @click="search">搜索</van-button>
      </template>
    </van-search>
    <p v-if="error" class="business-error" role="alert">
      {{ error }}
      <van-button native-type="button" size="mini" :disabled="loading" @click="load(pageNo + 1)">重试</van-button>
    </p>
    <van-loading v-if="loading" size="20">正在加载供应商</van-loading>
    <p v-else-if="!error && !options.length" class="business-muted">没有找到匹配的供应商</p>
    <van-button
      v-if="!error && pageNo * pageSize < total"
      native-type="button"
      size="small"
      :loading="loading"
      @click="load(pageNo + 1)"
    >更多供应商</van-button>
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { ProjectOutsourcingVendorApi, type ProjectOutsourcingVendorVO } from '@/api/mobileOutsourcing'

const props = defineProps<{ modelValue: string }>()
const emit = defineEmits<{ 'update:modelValue': [value: string] }>()
const selectedName = computed({
  get: () => props.modelValue,
  set: (value: string) => emit('update:modelValue', value),
})
const keyword = ref(''), options = ref<ProjectOutsourcingVendorVO[]>([])
const loading = ref(false), error = ref(''), total = ref(0), pageNo = ref(0)
const pageSize = 20
let generation = 0, appliedKeyword = ''

async function load(page: number) {
  if (loading.value) return
  const current = ++generation
  loading.value = true
  error.value = ''
  try {
    const result = await ProjectOutsourcingVendorApi.getVendorPage({
      pageNo: page, pageSize, name: appliedKeyword || undefined, status: 'ACTIVE',
    })
    if (current !== generation) return
    options.value = page === 1 ? result.list : [...options.value, ...result.list]
    total.value = result.total
    pageNo.value = page
  } catch (cause) {
    if (current === generation)
      error.value = cause instanceof Error ? cause.message : '供应商加载失败，请重试'
  } finally {
    if (current === generation) loading.value = false
  }
}
function search() {
  ++generation
  loading.value = false
  appliedKeyword = keyword.value.trim()
  options.value = []
  total.value = 0
  pageNo.value = 0
  void load(1)
}
onMounted(search)
onBeforeUnmount(() => ++generation)
</script>
