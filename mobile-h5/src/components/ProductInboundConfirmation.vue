<template>
  <section class="confirmation-card" aria-label="本次入库确认记录">
    <h2>本次入库确认记录</h2>
    <van-loading v-if="loading" vertical>入库已确认，正在读取确认记录</van-loading>
    <div v-else-if="loadError" data-testid="inbound-confirmation-error" role="alert">
      <strong>入库已确认，记录加载失败</strong>
      <p>{{ loadError }}</p>
      <p>仅重新读取记录，不会再次创建或确认入库。</p>
      <button type="button" class="secondary-action" data-testid="inbound-confirmation-retry" @click="loadRecord">重新读取记录</button>
    </div>
    <div v-else-if="record" data-testid="inbound-confirmation-summary">
      <dl class="confirmation-facts">
        <div><dt>入库单号</dt><dd>{{ record.inboundNo || '名称不可用' }}</dd></div>
        <div><dt>节点</dt><dd>确认入库</dd></div>
        <div><dt>单据状态</dt><dd>{{ statusLabel(record.status) }}</dd></div>
        <div><dt>确认人</dt><dd>{{ record.confirmUserName || (record.confirmUserId ? '名称不可用' : '未记录') }}</dd></div>
        <div><dt>确认时间</dt><dd>{{ displayDateTime(record.confirmTime) }}</dd></div>
        <div><dt>确认意见</dt><dd>未提供确认意见</dd></div>
      </dl>
    </div>
    <p v-if="navigationError" role="alert">{{ navigationError }}</p>
    <button type="button" class="primary-action" data-testid="inbound-return-home" :disabled="returning" @click="returnHome">返回首页</button>
  </section>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { getProductInbound, type ProductInbound } from '@/api/mobileAcceptance'
import { normalizeLongId } from '@/api/mobileReport'
import { formatDisplayDateTime } from '@/utils/dateDisplay'

const props = defineProps<{ inboundId: string }>()
const router = useRouter()
const record = ref<ProductInbound>()
const loading = ref(false)
const loadError = ref('')
const returning = ref(false)
const navigationError = ref('')

const statusLabels: Record<string, string> = { draft: '草稿', confirmed: '已确认', reversed: '已冲销' }
const statusLabel = (status: string) => statusLabels[status] || '未知状态'
const displayDateTime = (value: unknown) => formatDisplayDateTime(value, value == null || value === '' ? '未记录' : '日期异常')

const loadRecord = async () => {
  if (loading.value) return
  loading.value = true
  loadError.value = ''
  try {
    const result = await getProductInbound(props.inboundId)
    if (!result || normalizeLongId(result.id) !== props.inboundId) throw new Error('未返回本次入库记录')
    record.value = result
  } catch (reason) {
    loadError.value = reason instanceof Error && reason.message ? reason.message : '无法读取确认记录，请重试'
  } finally {
    loading.value = false
  }
}

const returnHome = async () => {
  if (returning.value) return
  returning.value = true
  navigationError.value = ''
  try {
    await router.replace('/home')
  } catch {
    navigationError.value = '入库已确认，返回首页失败，请重试'
  } finally {
    returning.value = false
  }
}

onMounted(loadRecord)
</script>

<style scoped>
.confirmation-card {
  display: grid;
  gap: 14px;
  margin-top: 22px;
  padding: 16px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: #fff;
}
.confirmation-card h2 { margin: 0; font-size: 18px; }
.confirmation-card p { font-size: 13px; line-height: 1.6; overflow-wrap: anywhere; }
.confirmation-card [role="alert"] { color: var(--ui-danger); }
.confirmation-card button { width: 100%; min-height: 48px; }
.confirmation-facts { display: grid; gap: 12px; margin: 0; }
.confirmation-facts > div { display: grid; grid-template-columns: 76px minmax(0, 1fr); gap: 8px; }
.confirmation-facts dt { color: var(--ui-text-secondary); }
.confirmation-facts dd { margin: 0; overflow-wrap: anywhere; }
</style>
