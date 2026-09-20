<template>
  <van-field
    :label="field === 'bizId' ? '业务单据' : '库存流水'"
    :model-value="modelValue ? selectedLabel : ''"
    readonly
    is-link
    placeholder="请选择"
    @click="open"
  >
    <template #button>
      <van-button v-if="modelValue" size="small" @click.stop="emit('update:modelValue', '')">
        清除
      </van-button>
    </template>
  </van-field>
  <van-popup v-model:show="visible" position="bottom" round style="height: 70vh">
    <van-nav-bar title="选择库存记录" right-text="关闭" @click-right="visible = false" />
    <van-search v-model="keyword" placeholder="搜索已加载的单据或物料名称" />
    <div style="height: calc(70vh - 110px); overflow: auto">
      <van-cell
        v-for="row in filtered"
        :key="row.id"
        :title="label(row)"
        :label="formatDisplayDateTime(row.createTime)"
        clickable
        @click="select(row)"
      />
      <p v-if="error" role="alert">{{ error }}</p>
      <van-button v-if="error || rows.length < total" block :loading="loading" @click="loadMore">
        {{ error ? '重新加载' : '加载更多' }}
      </van-button>
      <van-loading v-else-if="loading" />
      <van-empty v-else-if="!filtered.length" description="暂无匹配记录" />
    </div>
  </van-popup>
</template>
<script setup lang="ts">
import { computed, ref } from 'vue'
import { stockLedgerPage, type StockLedger } from '@/api/mobileWarehouse'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
const props = defineProps<{
  modelValue: string
  field: 'bizId' | 'ledgerId'
  projectId?: string
  materialId?: string
  bizType?: string
  bizId?: string
}>()
const emit = defineEmits<{
  'update:modelValue': [value: string]
  'business-change': [value: string]
}>()
const visible = ref(false),
  rows = ref<StockLedger[]>([]),
  total = ref(0),
  page = ref(1),
  keyword = ref(''),
  error = ref(''),
  loading = ref(false),
  selectedLabel = ref('已选择记录')
const label = (row: StockLedger) =>
  [
    props.field === 'ledgerId' ? `流水 ${row.id}` : '',
    row.bizNo || row.bizDescription || '业务单号未返回',
    row.materialName,
    row.projectName
  ]
    .filter(Boolean)
    .join(' · ')
const filtered = computed(() =>
  rows.value.filter((row) => label(row).includes(keyword.value.trim()))
)
const loadMore = async () => {
  if (loading.value) return
  loading.value = true
  error.value = ''
  try {
    const result = await stockLedgerPage({
      pageNo: page.value,
      pageSize: 50,
      projectId: props.projectId || undefined,
      materialId: props.materialId || undefined,
      bizType: props.bizType || undefined,
      bizId: props.field === 'ledgerId' ? props.bizId || undefined : undefined
    })
    rows.value.push(...(result.list || []))
    total.value = result.total
    page.value += 1
  } catch (e) {
    error.value = e instanceof Error ? e.message : '选项加载失败'
  } finally {
    loading.value = false
  }
}
const open = () => {
  if (loading.value) return
  visible.value = true
  rows.value = []
  total.value = 0
  page.value = 1
  keyword.value = ''
  void loadMore()
}
const select = (row: StockLedger) => {
  selectedLabel.value = label(row)
  if (props.field === 'bizId') emit('business-change', row.bizType)
  emit('update:modelValue', String(props.field === 'bizId' ? row.bizId : row.id))
  visible.value = false
}
</script>
