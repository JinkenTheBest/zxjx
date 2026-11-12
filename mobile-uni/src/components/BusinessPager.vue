<script setup lang="ts">
const props = defineProps<{ page: number; pageSize: number; total: number }>()
const emit = defineEmits<{ (event: 'update:page', value: number): void }>()
const change = (value: number) => emit('update:page', value)
</script>

<template>
  <view v-if="total > pageSize" class="pager">
    <button :disabled="page <= 1" @click="change(page - 1)">上一页</button>
    <text>第 {{ page }} / {{ Math.ceil(total / pageSize) }} 页</text>
    <button :disabled="page * pageSize >= total" @click="change(page + 1)">下一页</button>
  </view>
</template>

<style scoped>
.pager{display:flex;align-items:center;justify-content:space-between;gap:18rpx;margin:32rpx 0}.pager button{height:72rpx;margin:0;padding:0 24rpx;border:0;border-radius:14rpx;background:var(--zx-color-primary-soft);color:var(--zx-color-primary-dark);font-size:24rpx;line-height:72rpx}.pager button[disabled]{opacity:.45}.pager text{color:var(--zx-color-muted);font-size:23rpx}
</style>
