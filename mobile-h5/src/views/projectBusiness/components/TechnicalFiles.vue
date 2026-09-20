<template>
  <section class="business-card">
    <h3>{{ attachments ? '其他附件' : '图纸文件' }}</h3>
    <p v-if="error" class="business-error">
      {{ error }}
      <button v-if="attachments" type="button" @click="load">重试</button>
    </p>
    <ul>
      <li v-for="(file, index) in files" :key="file.url">
        <a :href="safeUrl(file.url)" target="_blank" rel="noopener noreferrer">{{ file.name }}</a>
        <van-button
          v-if="!readonly && !attachments"
          size="mini"
          native-type="button"
          @click="remove(index)"
        >
          移除
        </van-button>
      </li>
    </ul>
    <div v-if="!readonly" class="technical-file-picker">
      <input
        ref="fileInput"
        type="file"
        class="technical-file-input"
        :disabled="uploading"
        @change="upload"
      />
      <van-button
        native-type="button"
        icon="plus"
        plain
        type="primary"
        :loading="uploading"
        :disabled="uploading"
        @click="fileInput?.click()"
      >
        {{ uploading ? '正在上传' : '选择文件上传' }}
      </van-button>
      <p>支持图纸与附件，单个文件不超过 16MB</p>
    </div>
  </section>
</template>
<script setup lang="ts">
import { ref, watch } from 'vue'
import { request } from '@/utils/request'
import type { TechnicalDrawingFile } from '@/api/mobileProjectBusiness'
const props = defineProps<{
    modelValue?: TechnicalDrawingFile[]
    bizId?: string
    attachments?: boolean
    readonly?: boolean
  }>(),
  emit = defineEmits<{
    'update:modelValue': [TechnicalDrawingFile[]]
    uploading: [boolean]
  }>()
const files = ref<TechnicalDrawingFile[]>([]),
  uploading = ref(false),
  error = ref('')
const fileInput = ref<HTMLInputElement>()
function safeUrl(url: string) {
  try {
    const resolved = new URL(url, window.location.origin)
    return ['http:', 'https:'].includes(resolved.protocol) ? resolved.href : undefined
  } catch {
    return undefined
  }
}
watch(
  () => props.modelValue,
  (value) => {
    if (!props.attachments) files.value = [...(value || [])]
  },
  { immediate: true }
)
async function load() {
  if (!props.attachments || !props.bizId) return
  error.value = ''
  try {
    const items = await request.get<Array<{ fileName: string; fileUrl: string }>>({
      url: '/project/attachment/list',
      params: { objectCode: 'project_technical_prepare', bizId: props.bizId }
    })
    files.value = items.map((i) => ({ name: i.fileName, url: i.fileUrl }))
  } catch (e) {
    error.value = e instanceof Error ? e.message : '附件加载失败'
  }
}
watch(
  () => props.bizId,
  () => void load(),
  { immediate: true }
)
function remove(index: number) {
  files.value.splice(index, 1)
  emit('update:modelValue', [...files.value])
}
async function upload(event: Event) {
  const input = event.target as HTMLInputElement,
    file = input.files?.[0]
  if (!file) return
  if (file.size > 16 * 1024 * 1024) {
    error.value = '文件不能超过16MB'
    input.value = ''
    return
  }
  uploading.value = true
  emit('uploading', true)
  error.value = ''
  try {
    const url = await request.upload<string>({
      url: '/infra/file/upload',
      file,
      directory: 'project/technical'
    })
    if (!safeUrl(url)) throw new Error('上传返回的文件地址无效')
    if (props.attachments) {
      if (!props.bizId) throw new Error('请先保存技术准备单')
      await request.post({
        url: '/project/attachment/create',
        data: {
          objectCode: 'project_technical_prepare',
          bizId: props.bizId,
          fileName: file.name,
          fileUrl: url,
          fileType: file.type || 'application/octet-stream',
          fileSize: file.size
        }
      })
      await load()
    } else {
      files.value.push({ name: file.name, url })
      emit('update:modelValue', [...files.value])
    }
  } catch (e) {
    error.value = e instanceof Error ? e.message : '文件上传失败'
  } finally {
    uploading.value = false
    emit('uploading', false)
    input.value = ''
  }
}
</script>
<style scoped>
li {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin: 10px 0;
}
a {
  overflow-wrap: anywhere;
  color: #2878e8;
}
ul {
  padding: 0;
  list-style: none;
}
.technical-file-input {
  display: none;
}
.technical-file-picker {
  padding: 16px;
  border: 1px dashed #c9daef;
  border-radius: 12px;
  background: #f4f8ff;
}
.technical-file-picker p {
  margin: 10px 0 0;
  color: #61728c;
  font-size: 12px;
}
</style>
