<template>
  <van-field
    label="工序"
    :model-value="selectedName"
    placeholder="请选择工序"
    readonly
    is-link
    @click="open"
  >
    <template #button>
      <van-button v-if="modelValue" size="small" @click.stop="clear">清除</van-button>
    </template>
  </van-field>
  <van-popup v-model:show="visible" position="bottom" round style="height: 75vh; overflow: auto">
    <van-nav-bar title="选择工序" right-text="关闭" @click-right="visible = false" />
    <van-search v-model="keyword" placeholder="工序名称" @search="search" />
    <p v-if="error" class="business-error">
      {{ error }}
      <button @click="load">重试</button>
    </p>
    <van-loading v-if="loading" vertical>正在加载</van-loading>
    <template v-else>
      <van-cell
        v-for="item in items"
        :key="item.id"
        :title="item.processName"
        :label="item.projectName"
        clickable
        @click="choose(item)"
      />
      <van-empty v-if="!items.length && !error" description="暂无工序" />
      <van-pagination v-model="pageNo" :total-items="total" :items-per-page="20" @change="load" />
    </template>
  </van-popup>
</template>
<script setup lang="ts">
import { ref, watch } from 'vue'
import {
  ProjectProcessTaskApi as api,
  type ProjectProcessTaskVO
} from '@/api/mobileProjectBusiness'
const props = defineProps<{ modelValue?: string; projectId?: string }>(),
  emit = defineEmits<{ 'update:modelValue': [string]; change: [] }>()
const selectedName = ref(''),
  visible = ref(false),
  keyword = ref(''),
  items = ref<ProjectProcessTaskVO[]>([]),
  pageNo = ref(1),
  total = ref(0),
  loading = ref(false),
  error = ref('')
async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await api.getProcessTaskPage({
      pageNo: pageNo.value,
      pageSize: 20,
      processName: keyword.value || undefined,
      projectId: props.projectId || undefined
    })
    items.value = data.list
    total.value = data.total
  } catch (e) {
    error.value = e instanceof Error ? e.message : '工序加载失败'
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
function choose(item: ProjectProcessTaskVO) {
  selectedName.value = item.processName
  emit('update:modelValue', String(item.id))
  emit('change')
  visible.value = false
}
function clear() {
  selectedName.value = ''
  emit('update:modelValue', '')
  emit('change')
}
watch(() => props.projectId, clear)
</script>
