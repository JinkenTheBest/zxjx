<script setup lang="ts">
import { nextTick, onMounted, ref, watch } from 'vue'
import { onHide } from '@dcloudio/uni-app'
const props = withDefaults(defineProps<{ open: boolean; title: string; keyword?: string; searchPlaceholder?: string; searchAction?: boolean; tip?: string }>(), {
  keyword: '', searchPlaceholder: '输入名称搜索', searchAction: false, tip: '点击一项即可选择'
})
const emit = defineEmits<{
  (event: 'close'): void
  (event: 'update:keyword', value: string): void
  (event: 'search'): void
}>()
const popup = ref<{ open: (type: string) => void }>()
// 关闭时卸载实例，避免 uni-popup 的关闭延时干扰下一次打开。
const sync = async () => { if (!props.open) return; await nextTick(); if (props.open) popup.value?.open('center') }
watch(() => props.open, sync)
onMounted(sync)
onHide(() => { if (props.open) emit('close') })
const change = (event: { show: boolean }) => { if (!event.show && props.open) emit('close') }
const clear = () => { emit('update:keyword', ''); emit('search') }
</script>

<template>
  <uni-popup v-if="open" ref="popup" type="center" :safe-area="false" :animation="false" mask-background-color="rgba(24,40,37,.42)" @change="change">
    <view class="selection-panel" role="dialog" :aria-label="title">
      <view class="selection-heading"><view class="selection-heading__copy"><text class="selection-title">{{ title }}</text><text class="selection-tip">{{ tip }}</text></view><button class="selection-close" aria-label="关闭选择" @click="emit('close')"><uni-icons type="closeempty" :size="24" color="#727f80" /></button></view>
      <view class="selection-search">
        <view class="selection-search__input"><uni-search-bar :model-value="keyword" :placeholder="searchPlaceholder" :maxlength="128" :radius="8" bg-color="#f5f7fa" cancel-button="none" @update:model-value="emit('update:keyword', String($event))" @confirm="emit('search')" @clear="clear" /></view>
        <button v-if="searchAction" class="selection-search__submit" @click="emit('search')">搜索</button>
      </view>
      <scroll-view class="selection-scroll" scroll-y><view class="selection-list"><slot /></view></scroll-view>
      <view class="selection-footer"><slot name="footer"><button class="selection-cancel" @click="emit('close')">取消</button></slot></view>
    </view>
  </uni-popup>
</template>

<style scoped>
/* 面板尺寸受视口高度约束，操作区使用固定触控尺寸，避免宽屏rpx放大后挤没候选列表。 */
.selection-panel{display:flex;flex-direction:column;width:calc(100vw - 32px);max-width:496px;height:74vh;max-height:680px;min-height:0;overflow:hidden;border-radius:16px;background:#fff}
.selection-heading{display:flex;flex-shrink:0;align-items:flex-start;justify-content:space-between;gap:12px;padding:16px}.selection-heading__copy{display:flex;min-width:0;flex-direction:column;gap:6px}.selection-close{display:flex;align-items:center;justify-content:center;flex-shrink:0;width:44px;height:44px;margin:0;padding:0;border:0;background:transparent}.selection-title{color:var(--zx-color-title);font-size:18px;font-weight:600;line-height:1.5}.selection-tip{color:var(--zx-color-muted);font-size:13px;line-height:1.5}
.selection-search{display:flex;flex-shrink:0;align-items:center;gap:8px;padding:0 12px 12px;border-bottom:1px solid var(--zx-color-border)}.selection-search__input{flex:1;min-width:0}.selection-search__submit{flex-shrink:0;margin:0;padding:0 16px;border:0;border-radius:8px;background:var(--zx-color-primary);color:#fff;font-size:15px;line-height:44px}
.selection-scroll{flex:1;min-height:0;height:0}.selection-list{padding:6px 12px 12px}.selection-footer{flex-shrink:0;padding:12px 16px;border-top:1px solid var(--zx-color-border)}.selection-cancel{width:100%;min-height:44px;margin:0;padding:10px;border:1px solid var(--zx-color-border);border-radius:8px;background:#f5f7fa;color:var(--zx-color-title);font-size:16px;line-height:1.5}.selection-panel button::after{border:0}
</style>
