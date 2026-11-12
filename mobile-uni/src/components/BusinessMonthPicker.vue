<script setup lang="ts">
import { computed, ref } from 'vue'
import { today } from '@/domain/businessDisplay'

const props = withDefaults(defineProps<{ value?: string; disabled?: boolean; title?: string }>(), { value: '', disabled: false, title: '选择费用月份' })
const emit = defineEmits<{ (event: 'change', value: { detail: { value: string } }): void }>()
const open = ref(false), selected = ref(''), year = ref(2026), yearStart = ref(2020), choosingYear = ref(false)
const years = computed(() => Array.from({ length: 12 }, (_, i) => yearStart.value + i))
const monthValue = (month: number) => `${year.value}-${String(month).padStart(2, '0')}`
const show = () => {
  if (props.disabled) return
  selected.value = props.value || ''
  year.value = Number((/^\d{4}-(0[1-9]|1[0-2])$/.test(selected.value) ? selected.value : today()).slice(0, 4))
  yearStart.value = year.value - year.value % 12; choosingYear.value = false; open.value = true
}
const move = (delta: number) => {
  if (choosingYear.value) { const next = yearStart.value + delta * 12; if (next >= 996 && next <= 9996) yearStart.value = next }
  else if (year.value + delta >= 1000 && year.value + delta <= 9999) year.value += delta
}
const chooseYear = (value: number) => { year.value = value; choosingYear.value = false }
const chooseMonth = (value: number) => { selected.value = monthValue(value) }
const clear = () => { selected.value = '' }
const cancel = () => { open.value = false }
const confirm = () => { emit('change', { detail: { value: selected.value } }); open.value = false }
</script>

<template>
  <view class="month-picker">
    <view role="button" :aria-label="title" :aria-disabled="disabled" class="month-trigger" :class="{ disabled }" @click.stop.prevent="show"><slot>{{ value || '请选择月份' }}</slot></view>
    <view v-if="open" class="month-mask" @click="cancel" @touchmove.stop.prevent>
      <view class="month-sheet" @click.stop @touchmove.stop>
        <view class="month-handle" />
        <view class="month-head"><text>{{ title }}</text><button data-action="month-cancel" @click="cancel">取消</button></view>
        <view class="month-year"><button aria-label="上一年或上一组年份" @click="move(-1)">‹</button><button @click="choosingYear=!choosingYear">{{ choosingYear ? yearStart+'—'+(yearStart+11)+'年' : year+'年' }} <uni-icons type="bottom" :size="18" color="#727f80" /></button><button aria-label="下一年或下一组年份" @click="move(1)">›</button></view>
        <view v-if="choosingYear" class="month-options"><button v-for="value in years" :key="value" :disabled="value<1000 || value>9999" @click="chooseYear(value)">{{ value }}年</button></view>
        <view v-else class="month-options"><button v-for="month in 12" :key="month" :data-month="monthValue(month)" :class="{ active: selected===monthValue(month) }" @click="chooseMonth(month)">{{ month }}月</button></view>
        <view class="month-foot"><button data-action="month-clear" @click="clear">清空</button><button class="month-confirm" data-action="month-confirm" @click="confirm">确认{{ selected ? ' '+selected : '' }}</button></view>
      </view>
    </view>
  </view>
</template>

<style scoped>
.month-picker{width:100%}.month-trigger{cursor:pointer}.disabled{opacity:.5}.month-mask{position:fixed;inset:0;z-index:1400;display:flex;align-items:flex-end;justify-content:center;padding:0 18rpx;background:rgba(25,43,39,.32)}.month-sheet{width:100%;max-width:520px;padding:14rpx 28rpx calc(24rpx + env(safe-area-inset-bottom));border-radius:28rpx 28rpx 0 0;background:#fff;animation:month-enter .18s ease-out}.month-handle{width:60rpx;height:6rpx;margin:0 auto 12rpx;border-radius:99rpx;background:#dce3dc}.month-head,.month-year{display:flex;align-items:center;justify-content:space-between}.month-head{color:var(--zx-color-title);font-size:30rpx;font-weight:600}.month-head button{margin:0;padding:0 8rpx;background:transparent;color:var(--zx-color-muted);font-size:26rpx;line-height:70rpx}.month-year{margin:10rpx 0 16rpx}.month-year button{margin:0;padding:0 20rpx;background:transparent;color:var(--zx-color-title);font-size:30rpx;line-height:72rpx}.month-options{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:14rpx;min-height:380rpx;align-content:center}.month-options button{height:74rpx;margin:0;padding:0;border-radius:14rpx;background:#f5f7f3;color:var(--zx-color-title);font-size:28rpx;line-height:74rpx}.month-options .active{background:var(--zx-color-primary-soft);color:var(--zx-color-primary-dark)}.month-foot{display:flex;gap:12rpx;margin-top:24rpx;padding-top:20rpx;border-top:1rpx solid var(--zx-color-border)}.month-foot button{height:78rpx;margin:0;padding:0 18rpx;background:transparent;color:var(--zx-color-primary-dark);font-size:26rpx;line-height:78rpx}.month-foot .month-confirm{flex:1;border-radius:14rpx;background:var(--zx-color-primary);color:#fff}.month-sheet button{border:0}.month-sheet button::after{border:0}.month-sheet button[disabled]{opacity:.3}@keyframes month-enter{from{opacity:0;transform:translateY(20rpx)}to{opacity:1;transform:translateY(0)}}@media(prefers-reduced-motion:reduce){.month-sheet{animation:none}}
/* #ifdef H5 */
.month-sheet{box-sizing:border-box;max-height:calc(100vh - 16px);overflow-y:auto;overscroll-behavior:contain}
/* 宽屏尺寸按既有520px手机画布封顶，避免rpx随浏览器宽度继续放大。 */
@media(min-width:521px){
  .month-mask{padding:0 12.48px}
  .month-sheet{padding:9.71px 19.41px calc(16.64px + env(safe-area-inset-bottom));border-radius:19.41px 19.41px 0 0}
  .month-handle{width:41.6px;height:4.16px;margin-bottom:8.32px}
  .month-head{font-size:20.8px}
  .month-head button{padding:0 5.55px;font-size:18.03px;line-height:48.53px}
  .month-year{margin:6.93px 0 11.09px}
  .month-year button{padding:0 13.87px;font-size:20.8px;line-height:49.92px}
  .month-options{gap:9.71px;min-height:263.47px}
  .month-options button{height:51.31px;border-radius:9.71px;font-size:19.41px;line-height:51.31px}
  .month-foot{gap:8.32px;margin-top:16.64px;padding-top:13.87px;border-top-width:.69px}
  .month-foot button{height:54.08px;padding:0 12.48px;font-size:18.03px;line-height:54.08px}
  .month-foot .month-confirm{border-radius:9.71px}
}
/* #endif */
</style>
