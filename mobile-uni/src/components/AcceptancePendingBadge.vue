<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { onHide, onShow } from '@dcloudio/uni-app'
import { getAcceptancePendingTotal } from '@/api/quality'
import { acceptanceQueryPermission } from '@/domain/acceptanceAccess'
import { authState } from '@/stores/auth'

const total = ref<number>()
const failed = ref(false)
const authorized = computed(() => {
  if (!authState.token || !authState.ready) return false
  const permissions = authState.permissions
  return permissions.includes('*:*:*') || (permissions.includes(acceptanceQueryPermission)
    && permissions.includes('project:acceptance-application:process'))
})
const label = computed(() => failed.value ? '待检验数量暂不可用' : `待检验 ${total.value} 项`)
let active = true
let disposed = false
let sequence = 0
let timer: ReturnType<typeof setInterval> | undefined
let loading = false

const refresh = async () => {
  if (disposed || !active || !authorized.value || loading) return
  const request = ++sequence
  const token = authState.token
  loading = true
  try {
    const result = await getAcceptancePendingTotal()
    if (active && request === sequence && token === authState.token && authorized.value) {
      total.value = result
      failed.value = false
    }
  } catch (reason) {
    if (active && request === sequence && token === authState.token && authorized.value) {
      failed.value = true
      console.error('待检验数量读取：更新失败', reason)
    }
  } finally {
    if (request === sequence) loading = false
  }
}
const pause = () => {
  active = false
  sequence++
  loading = false
  total.value = undefined
  failed.value = false
  if (timer) clearInterval(timer)
  timer = undefined
}
const resume = () => {
  if (disposed) return
  active = true
  if (!timer) timer = setInterval(() => { void refresh() }, 30000)
  void refresh()
}
watch([() => authState.token, authorized], () => {
  sequence++
  loading = false
  total.value = undefined
  failed.value = false
  void refresh()
})
onMounted(resume)
onShow(resume)
onHide(pause)
onBeforeUnmount(() => { disposed = true; pause() })
</script>

<template>
  <text v-if="authorized && (failed || (total !== undefined && total > 0))" class="acceptance-badge" :class="{ 'acceptance-badge--failed': failed }" :aria-label="label">{{ failed ? '?' : (total ?? 0) > 99 ? '99+' : total }}</text>
</template>

<style scoped>
.acceptance-badge{position:absolute;top:8rpx;right:10rpx;z-index:1;display:flex;align-items:center;justify-content:center;min-width:32rpx;height:32rpx;box-sizing:border-box;padding:0 7rpx;border:2rpx solid #fff;border-radius:99rpx;background:#e5484d;color:#fff;font-size:19rpx;font-weight:700;line-height:1}
.acceptance-badge--failed{background:#b7791f}
</style>
