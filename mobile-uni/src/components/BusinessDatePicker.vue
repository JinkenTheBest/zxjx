<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { onHide } from '@dcloudio/uni-app'
import { dateAllowed, parseCalendarDate } from '@/domain/businessCalendar'
const props = withDefaults(defineProps<{ value?: string | null; start?: string; end?: string; disabled?: boolean; title?: string }>(), {
  value: '', start: '', end: '', disabled: false, title: '选择日期'
})
const emit = defineEmits<{ (event: 'change', value: { detail: { value: string } }): void }>()
const picker = ref<{ close: () => void }>()
const rangeError = computed(() => Boolean(props.start && !parseCalendarDate(props.start) || props.end && !parseCalendarDate(props.end) || props.start && props.end && props.start > props.end))
const error = ref('')
const change = (value: unknown) => {
  if (props.disabled || rangeError.value) return
  if (typeof value !== 'string' || value && !dateAllowed(value, props.start, props.end)) { error.value = '日期选择：请选择允许范围内的日期'; return }
  error.value = ''; emit('change', { detail: { value } })
}
watch(() => [props.disabled, props.start, props.end], () => { error.value = ''; picker.value?.close() })
onHide(() => picker.value?.close())
</script>

<template>
  <!-- 日历点击不能交给外层label，否则会关联触发本组件的清空按钮。 -->
  <view class="date-picker" @click.stop>
    <view class="date-picker__row">
      <view class="date-picker__control">
        <uni-datetime-picker ref="picker" type="date" :model-value="value || ''" :start="start" :end="end" :disabled="disabled || rangeError" :clear-icon="false" @change="change">
          <view class="date-picker__trigger" :class="{ 'date-picker__trigger--disabled': disabled }" :aria-label="title">
            <view class="date-picker__value"><slot>{{ value || title }}</slot></view>
            <uni-icons type="calendar" :size="19" color="#727f80" />
          </view>
        </uni-datetime-picker>
      </view>
      <button v-if="value && !disabled && !rangeError" class="date-picker__clear" aria-label="清空日期" @click.stop="change('')">
        <uni-icons type="clear" :size="17" color="#9aa5ad" />
      </button>
    </view>
    <text v-if="rangeError || error" class="date-picker__error">{{ rangeError ? '日期选择：起止范围不正确，请核对日期配置。' : error }}</text>
  </view>
</template>

<style scoped>
.date-picker { position: relative; width: 100%; min-width: 0; }
.date-picker__row { display: flex; align-items: center; gap: 8rpx; }
.date-picker__control { flex: 1; min-width: 0; }
.date-picker__trigger { display: flex; align-items: center; gap: 12rpx; min-height: 84rpx; cursor: pointer; }
.date-picker__value { flex: 1; min-width: 0; font-size: 26rpx; line-height: 1.5; }
.date-picker__trigger--disabled { opacity: .55; cursor: default; }
.date-picker__clear {
  display: flex;
  flex: 0 0 64rpx;
  align-items: center;
  justify-content: center;
  width: 64rpx;
  height: 84rpx;
  margin: 0;
  padding: 0;
  background: transparent;
  border: 0;
  line-height: 1;
}
.date-picker__clear::after { border: 0; }
.date-picker__error { display: block; margin-top: 12rpx; color: var(--zx-color-danger); font-size: 24rpx; line-height: 1.5; }
</style>
