<template>
  <el-tag :type="tagType" effect="light" round>
    {{ getStatusText(value) }}
  </el-tag>
</template>

<script lang="ts" setup>
import { getStatusLevel, getStatusText } from './format'

defineOptions({ name: 'ProjectStatusTag' })

const props = defineProps<{
  value?: string | number | boolean
}>()

const tagType = computed(() => getStatusLevel(props.value))
</script>
