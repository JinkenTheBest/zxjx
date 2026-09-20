<template>
  <div>
    <strong>扩展字段</strong>
    <div v-for="(item, index) in fields" :key="index">
      <van-field v-model="item.key" label="字段名称" @update:model-value="emitValue" />
      <van-field v-model="item.value" label="字段内容" @update:model-value="emitValue">
        <template #button>
          <van-button size="small" native-type="button" @click="remove(index)">移除</van-button>
        </template>
      </van-field>
    </div>
    <van-button size="small" native-type="button" @click="fields.push({ key: '', value: '' })">
      新增字段
    </van-button>
  </div>
</template>
<script setup lang="ts">
import { ref, watch } from 'vue'
const props = defineProps<{ modelValue?: Record<string, unknown> }>(),
  emit = defineEmits<{ 'update:modelValue': [Record<string, unknown>] }>()
const fields = ref<Array<{ key: string; value: string }>>([])
watch(
  () => props.modelValue,
  (value) => {
    const entries = Object.entries(value || {})
    if (
      JSON.stringify(
        Object.fromEntries(
          fields.value.filter((i) => i.key.trim()).map((i) => [i.key.trim(), i.value])
        )
      ) !== JSON.stringify(value || {})
    )
      fields.value = entries.map(([key, v]) => ({
        key,
        value: typeof v === 'string' ? v : JSON.stringify(v)
      }))
  },
  { immediate: true }
)
function emitValue() {
  emit(
    'update:modelValue',
    Object.fromEntries(fields.value.filter((i) => i.key.trim()).map((i) => [i.key.trim(), i.value]))
  )
}
function remove(index: number) {
  fields.value.splice(index, 1)
  emitValue()
}
</script>
