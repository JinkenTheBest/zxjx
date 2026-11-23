<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from 'vue'
import { getReconciliationPreview, type ReconciliationPreview } from '@/api/outsourcing'
import BusinessState from '@/components/BusinessState.vue'
import ReconciliationAmounts from './ReconciliationAmounts.vue'

const props = defineProps<{ id: string; payableTaxShown?: boolean }>()
const detail = ref<ReconciliationPreview>()
const loading = ref(false)
const error = ref('')
let generation = 0
const load = async () => {
  const request = ++generation
  detail.value = undefined; error.value = ''; loading.value = true
  try {
    const result = await getReconciliationPreview(props.id)
    if (request === generation) detail.value = result
  } catch (reason) {
    if (request === generation) error.value = reason instanceof Error ? reason.message : '外协对账费用预览：读取失败'
  } finally { if (request === generation) loading.value = false }
}
watch(() => props.id, () => { void load() }, { immediate: true })
onBeforeUnmount(() => { generation++ })
</script>

<template>
  <view class="preview-section">
    <text class="preview-note">根据已保存草稿和当前已确认返回计算，未入账；正式确认时重新计算。</text>
    <BusinessState v-if="loading" type="loading" title="正在读取预计费用" />
    <template v-else-if="error"><text class="form-error">{{ error }}</text><button class="secondary-submit" @click="load">重新读取预览</button></template>
    <ReconciliationAmounts v-else-if="detail" :detail="detail" :payable-tax-shown="payableTaxShown" preview />
  </view>
</template>

<style scoped>
.preview-section{margin-top:20rpx}.preview-note{display:block;padding:18rpx;background:var(--zx-color-primary-soft);border-radius:12rpx;color:var(--zx-color-muted);font-size:23rpx;line-height:1.6}
.form-error { padding: 0; background: transparent; overflow-wrap: anywhere; }
</style>
