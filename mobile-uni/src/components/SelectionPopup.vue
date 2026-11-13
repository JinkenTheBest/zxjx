<script setup lang="ts">
// #ifndef MP-WEIXIN
import { nextTick, onMounted, ref, watch } from 'vue'
// #endif

const props = defineProps<{ open: boolean }>()
const emit = defineEmits<{ (event: 'close'): void }>()
const close = () => emit('close')

// #ifndef MP-WEIXIN
const popup = ref<{ open: (type: string) => void }>()
// 关闭时卸载实例，避免 uni-popup 的关闭延时干扰下一次打开。
const sync = async () => {
  if (!props.open) return
  await nextTick()
  if (props.open) popup.value?.open('center')
}
watch(() => props.open, sync)
onMounted(sync)
const change = (event: { show: boolean }) => {
  if (!event.show && props.open) close()
}
// #endif
</script>

<template>
  <!-- #ifdef MP-WEIXIN -->
  <root-portal v-if="props.open">
    <view class="selection-popup">
      <view class="selection-popup__mask" @click.stop="close" @touchmove.stop.prevent />
      <slot />
    </view>
  </root-portal>
  <!-- #endif -->
  <!-- #ifndef MP-WEIXIN -->
  <uni-popup v-if="props.open" ref="popup" type="center" :safe-area="false" :animation="false" mask-background-color="rgba(24,40,37,.42)" @change="change">
    <slot />
  </uni-popup>
  <!-- #endif -->
</template>

<style scoped>
/* #ifdef MP-WEIXIN */
.selection-popup {
  position: fixed;
  inset: 0;
  z-index: 1400;
  display: flex;
  align-items: center;
  justify-content: center;
}

.selection-popup__mask {
  position: absolute;
  inset: 0;
  background: rgba(24, 40, 37, .42);
}
/* #endif */
</style>
