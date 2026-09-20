<template>
  <van-button
    v-if="permitted(domain, permission || action)"
    size="small"
    :type="action === 'delete' || action === 'reverse' ? 'danger' : 'default'"
    @click="begin"
  >
    {{ label }}
  </van-button>
</template>
<script setup lang="ts">
import { inject } from 'vue'
import { permitted } from './useOutsourcingRegister'
import { openOutsourcingActionKey } from './actionPage'
const props = defineProps<{
  domain: string
  action: string
  permission?: string
  label: string
  subject: string
  run: (reason: string, requestId: string) => Promise<unknown>
}>()
const emit = defineEmits<{ success: [] }>()
const openAction = inject(openOutsourcingActionKey)
function begin() {
  if (!openAction) throw new Error('操作页面尚未初始化')
  openAction({ ...props, success: () => emit('success') })
}
</script>
