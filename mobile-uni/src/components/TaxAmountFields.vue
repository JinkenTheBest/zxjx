<script setup lang="ts">
import { computed } from 'vue'
import { eventValue } from '@/domain/businessDisplay'
import { deriveTaxAmount, taxRateError, TAX_RATE_NOTE } from '@/domain/taxAmount'

const props = withDefaults(defineProps<{
  amount?: string
  taxRate?: string
  amountLabel: string
  netLabel?: string
  locked?: boolean
  amountDisabled?: boolean
  placeholder?: string
}>(), { amount: '', taxRate: '0', netLabel: '税后金额' })
const emit = defineEmits<{
  (event: 'update:amount', value: string): void
  (event: 'update:taxRate', value: string): void
}>()
const net = computed(() => deriveTaxAmount(props.amount, props.taxRate))
const error = computed(() => taxRateError(props.taxRate))
</script>

<template>
  <view class="tax-fields">
    <text class="tax-fields__note">{{ TAX_RATE_NOTE }}</text>
    <view class="tax-fields__row">
      <label class="tax-fields__field">
        <text>{{ amountLabel }}</text>
        <input class="tax-fields__control" :class="{ 'tax-fields__control--readonly': amountDisabled }"
          :value="amount" type="digit" :maxlength="32" :placeholder="placeholder" :disabled="amountDisabled"
          :aria-label="amountLabel" @input="emit('update:amount', eventValue($event))" />
      </label>
      <label class="tax-fields__field">
        <text>税率（%）</text>
        <input class="tax-fields__control" :class="{ 'tax-fields__control--readonly': locked }" :value="taxRate"
          type="digit" :maxlength="20" placeholder="0" :disabled="locked" aria-label="税率（%）"
          @input="emit('update:taxRate', eventValue($event))" />
      </label>
      <view class="tax-fields__field">
        <text>{{ netLabel }}</text>
        <view class="tax-fields__control tax-fields__control--readonly tax-fields__result"
          :aria-label="netLabel">{{ net ?? '—' }}</view>
      </view>
    </view>
    <text v-if="error" class="tax-fields__error">{{ error }}</text>
  </view>
</template>

<style scoped>
.tax-fields { min-width: 0; margin-top: 24rpx; }
.tax-fields__row { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, .8fr) minmax(0, 1.25fr); gap: 12rpx; }
.tax-fields__note, .tax-fields__error { display: block; font-size: 22rpx; line-height: 1.5; }
.tax-fields__note { margin-bottom: 8rpx; color: var(--zx-color-muted); }
.tax-fields__error { margin-top: 8rpx; color: var(--zx-color-danger); }
.tax-fields__field { display: flex; min-width: 0; flex-direction: column; gap: 8rpx; }
.tax-fields__field > text { min-height: 34rpx; color: var(--zx-color-text); font-size: 23rpx; line-height: 1.45; }
.tax-fields__control {
  box-sizing: border-box;
  width: 100%;
  min-width: 0;
  height: 80rpx;
  padding: 0 12rpx;
  border: 1rpx solid var(--zx-color-border);
  border-radius: var(--zx-radius-control);
  background: #f7f9fa;
  color: var(--zx-color-title);
  font-size: 26rpx;
}
.tax-fields__control--readonly { background: #f0f3f5; color: var(--zx-color-muted); }
.tax-fields__result { display: flex; align-items: center; height: auto; min-height: 80rpx; padding-block: 8rpx; word-break: break-all; overflow-wrap: anywhere; }
@media (max-width: 340px) {
  .tax-fields__row { grid-template-columns: minmax(0, 1fr); }
}
</style>
