<script setup lang="ts">
import { computed } from 'vue'

defineOptions({ options: { virtualHost: true } })

const props = defineProps<{ name: string }>()
const source = computed(() => `/static/icons/${props.name}.png`)
</script>

<template>
  <image class="app-icon" :src="source" mode="aspectFit" />
</template>

<style scoped>
.app-icon { display: block; width: 100%; height: 100%; }
</style>
