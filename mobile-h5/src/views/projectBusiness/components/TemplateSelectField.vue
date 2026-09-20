<template>
  <van-field
    label="工序模板"
    :model-value="selectedName"
    placeholder="请选择启用的模板"
    readonly
    is-link
    @click="open"
  />
  <van-popup v-model:show="visible" position="bottom" round style="height: 75vh; overflow: auto">
    <van-nav-bar title="选择工序模板" right-text="关闭" @click-right="visible = false" />
    <van-search v-model="keyword" placeholder="模板名称" @search="search" />
    <p v-if="error" class="business-error">
      {{ error }}
      <button @click="load">重试</button>
    </p>
    <van-loading v-if="loading" vertical>正在加载</van-loading>
    <template v-else>
      <van-cell
        v-for="item in items"
        :key="item.id"
        :title="item.templateName"
        :label="item.templateCode"
        clickable
        @click="choose(item)"
      />
      <van-empty v-if="!items.length && !error" description="暂无启用模板" />
      <van-pagination v-model="pageNo" :total-items="total" :items-per-page="20" @change="load" />
    </template>
  </van-popup>
</template>
<script setup lang="ts">
import { ref } from 'vue'
import {
  ProjectProcessTemplateApi as api,
  type ProjectProcessTemplateVO
} from '@/api/mobileProjectBusiness'
defineProps<{ modelValue?: string }>()
const emit = defineEmits<{ 'update:modelValue': [string] }>()
const selectedName = ref(''),
  visible = ref(false),
  keyword = ref(''),
  items = ref<ProjectProcessTemplateVO[]>([]),
  pageNo = ref(1),
  total = ref(0),
  loading = ref(false),
  error = ref('')
async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await api.getProcessTemplatePage({
      pageNo: pageNo.value,
      pageSize: 20,
      templateName: keyword.value || undefined,
      enabled: true
    })
    items.value = data.list
    total.value = data.total
  } catch (e) {
    error.value = e instanceof Error ? e.message : '模板加载失败'
  } finally {
    loading.value = false
  }
}
function search() {
  pageNo.value = 1
  void load()
}
function open() {
  visible.value = true
  search()
}
function choose(item: ProjectProcessTemplateVO) {
  selectedName.value = item.templateName
  emit('update:modelValue', String(item.id))
  visible.value = false
}
</script>
