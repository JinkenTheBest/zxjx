<template>
  <div v-if="!disabled" class="upload-file">
    <el-upload
      v-model:file-list="fileList"
      :action="uploadUrl"
      :accept="acceptedFileTypes"
      :auto-upload="autoUpload"
      :before-upload="beforeUpload"
      :disabled="disabled || uploadNumber > 0"
      :drag="drag"
      :http-request="httpRequest"
      :limit="props.limit"
      :multiple="props.limit > 1"
      :on-error="handleUploadError"
      :on-exceed="handleExceed"
      :on-remove="handleRemove"
      :on-success="handleFileSuccess"
      :show-file-list="true"
      class="upload-file-uploader"
      name="file"
    >
      <el-button :disabled="uploadNumber > 0" type="primary">
        <Icon icon="ep:upload-filled" />
        选取文件
      </el-button>
      <template v-if="isShowTip" #tip>
        <div class="upload-file__tip">
          <span>单个文件不超过 <strong>{{ fileSize }} MB</strong></span>
          <span>支持 <strong>{{ fileType.join('、') }}</strong> 格式</span>
        </div>
      </template>
      <template #file="row">
        <div class="upload-file__item">
          <span class="upload-file__name" :title="row.file.name">{{ row.file.name }}</span>
          <div class="upload-file__actions">
            <el-link
              v-if="row.file.url"
              :href="row.file.url"
              :underline="false"
              download
              target="_blank"
              type="primary"
            >下载</el-link>
            <span v-else>上传中…</span>
            <el-button :disabled="uploadNumber > 0" link type="danger" @click="handleRemove(row.file)">删除</el-button>
          </div>
        </div>
      </template>
    </el-upload>
    <p v-if="uploadError" class="upload-file__error" role="alert">{{ uploadError }}</p>
  </div>

  <!-- 上传操作禁用时 -->
  <div v-if="disabled" class="upload-file">
    <div v-for="(file, index) in fileList" :key="index" class="upload-file__item file-list-item">
      <span class="upload-file__name" :title="file.name">{{ file.name }}</span>
      <div class="upload-file__actions">
        <el-link :href="file.url" :underline="false" download target="_blank" type="primary">
          下载
        </el-link>
      </div>
    </div>
  </div>
</template>
<script lang="ts" setup>
import { propTypes } from '@/utils/propTypes'
import type { PropType } from 'vue'
import type { UploadProps, UploadRawFile, UploadUserFile } from 'element-plus'
import { isString } from '@/utils/is'
import { useUpload } from '@/components/UploadFile/src/useUpload'
import { UploadFile } from 'element-plus/es/components/upload/src/upload'
import { getBusinessErrorMessage } from '@/config/axios/businessError.mjs'

defineOptions({ name: 'UploadFile' })

const message = useMessage() // 消息弹窗
interface UploadedFileMetadata {
  url: string
  name: string
  type: string
  size: number
}
const emit = defineEmits<{
  'update:modelValue': [value: string | string[]]
  uploaded: [file: UploadedFileMetadata]
  uploading: [value: boolean]
  'upload-error': [value: string]
}>()

const props = defineProps({
  modelValue: propTypes.oneOfType<string | string[]>([String, Array<String>]).isRequired,
  fileNames: { type: Object as PropType<Record<string, string>>, default: () => ({}) },
  fileType: propTypes.array.def([
    'jpg',
    'jpeg',
    'png',
    'gif',
    'webp',
    'doc',
    'docx',
    'xls',
    'xlsx',
    'ppt',
    'pptx',
    'txt',
    'pdf',
    'csv',
    'zip',
    'rar',
    '7z'
  ]), // 默认覆盖项目业务常用图片、文档与压缩包；页面可显式传入更窄范围
  fileSize: propTypes.number.def(5), // 大小限制(MB)
  limit: propTypes.number.def(5), // 数量限制
  autoUpload: propTypes.bool.def(true), // 自动上传
  drag: propTypes.bool.def(false), // 拖拽上传
  isShowTip: propTypes.bool.def(true), // 是否显示提示
  disabled: propTypes.bool.def(false), // 是否禁用上传组件 ==> 非必传（默认为 false）
  directory: propTypes.string.def(undefined), // 上传目录 ==> 非必传（默认为 undefined）
  preventDuplicateNames: propTypes.bool.def(false)
})

// ========== 上传相关 ==========
const uploadList = ref<UploadUserFile[]>([])
const fileList = ref<UploadUserFile[]>([])
const uploadNumber = ref<number>(0)
const uploadError = ref('')

const { uploadUrl, httpRequest } = useUpload(props.directory, true)
const acceptedFileTypes = computed(() => props.fileType.map((type: string) => `.${type}`).join(','))

const getFileDisplayName = (url: string) => {
  const path = url.split(/[?#]/, 1)[0]
  const encodedName = path.substring(path.lastIndexOf('/') + 1)
  if (!encodedName) return '附件'
  try {
    return decodeURIComponent(encodedName)
  } catch {
    return encodedName
  }
}

// 文件上传之前判断
const beforeUpload: UploadProps['beforeUpload'] = (file: UploadRawFile) => {
  let fileExtension = ''
  if (file.name.lastIndexOf('.') > -1) {
    fileExtension = file.name.slice(file.name.lastIndexOf('.') + 1).toLowerCase()
  }
  const fileMimeType = file.type.toLowerCase()
  const isAllowedType = props.fileType.some((type: string) => {
    const normalizedType = type.toLowerCase()
    return fileExtension === normalizedType || fileMimeType.includes(normalizedType)
  })
  const isLimit = file.size < props.fileSize * 1024 * 1024
  if (props.preventDuplicateNames && fileList.value.some(item => item.uid !== file.uid && item.name.toLowerCase() === file.name.toLowerCase())) {
    const reason = '文件名重复，请先移除同名附件或重命名文件'
    message.error(reason)
    emit('upload-error', reason)
    return false
  }
  if (!isAllowedType) {
    message.error(`文件格式不正确, 请上传${props.fileType.join('/')}格式!`)
    emit('upload-error', '文件格式不正确，请重新选择')
    return false
  }
  if (!isLimit) {
    message.error(`上传文件大小不能超过${props.fileSize}MB!`)
    emit('upload-error', `上传文件大小不能超过${props.fileSize}MB`)
    return false
  }
  if (uploadNumber.value === 0) uploadError.value = ''
  // 只有在验证通过后才增加计数器
  uploadNumber.value++
  emit('uploading', true)
  return true
}
// 处理上传的文件发生变化
// const handleFileChange = (uploadFile: UploadFile): void => {
//   uploadRef.value.data.path = uploadFile.name
// }
// 文件上传成功
const handleFileSuccess: UploadProps['onSuccess'] = (res: any, uploadFile): void => {
  const rawFile = uploadFile.raw
  message.success('上传成功')
  // 删除自身
  const index = fileList.value.findIndex((item) => item.uid === uploadFile.uid)
  if (index >= 0) fileList.value.splice(index, 1)
  uploadList.value.push({ uid: uploadFile.uid, name: rawFile?.name || getFileDisplayName(res.data), url: res.data })
  if (!rawFile) {
    message.error('上传文件缺少原始元数据')
    finishUploadBatch()
    return
  }
  emit('uploaded', {
    url: res.data,
    name: rawFile.name,
    type: rawFile.type,
    size: rawFile.size
  })
  finishUploadBatch()
}
// 成功与失败都结算批次，避免一份失败后其他已上传文件无法写回表单。
const finishUploadBatch = () => {
  if (uploadList.value.length !== uploadNumber.value) return
  fileList.value.push(...uploadList.value)
  uploadList.value = []
  uploadNumber.value = 0
  emitUpdateModelValue()
  emit('uploading', false)
}
// 文件数超出提示
const handleExceed: UploadProps['onExceed'] = (): void => {
  message.error(`上传文件数量不能超过${props.limit}个!`)
  emit('upload-error', `上传文件数量不能超过${props.limit}个`)
}
// 上传错误提示
const handleUploadError: UploadProps['onError'] = (error): void => {
  const reason = getBusinessErrorMessage(error, '文件上传')
  uploadError.value = reason.startsWith('文件上传失败') ? reason : `文件上传失败：${reason}`
  emit('upload-error', uploadError.value)
  uploadNumber.value = Math.max(0, uploadNumber.value - 1)
  finishUploadBatch()
}
defineExpose({ clearUploadError: () => { uploadError.value = '' } })
// 删除上传文件
const handleRemove = (file: UploadFile) => {
  if (uploadNumber.value > 0) return
  const index = fileList.value.findIndex((item) =>
    file.uid != null ? item.uid === file.uid : !!file.url && item.url === file.url
  )
  if (index > -1) {
    fileList.value.splice(index, 1)
    emitUpdateModelValue()
  }
}

// 监听模型绑定值变动
watch(
  () => [props.modelValue, props.fileNames] as const,
  ([val]) => {
    if (!val) {
      fileList.value = [] // fix：处理掉缓存，表单重置后上传组件的内容并没有重置
      return
    }

    const urls = isString(val) ? val.split(',').filter(Boolean) : (val as string[])
    const currentUrls = fileList.value.map((file) => file.url || '')
    if (urls.length === currentUrls.length && urls.every((url, index) => url === currentUrls[index])) {
      fileList.value.forEach((file) => { if (file.url && props.fileNames[file.url]) file.name = props.fileNames[file.url] })
      return // v-model 同值回写时保留刚上传文件的原始名称
    }
    const pendingFiles = fileList.value.filter((file) => !file.url)
    fileList.value = [...urls.map((url) => ({ name: props.fileNames[url] || getFileDisplayName(url), url })), ...pendingFiles]
  },
  { immediate: true, deep: true }
)
// 发送文件链接列表更新
const emitUpdateModelValue = () => {
  // 情况1：数组结果
  let result: string | string[] = fileList.value.filter((file) => file.url).map((file) => file.url!)
  // 情况2：逗号分隔的字符串
  if (props.limit === 1 || isString(props.modelValue)) {
    result = result.join(',')
  }
  emit('update:modelValue', result)
}
</script>
<style lang="scss" scoped>
.upload-file-uploader {
  margin-bottom: 5px;
}

.upload-file__error {
  margin: 4px 0 0;
  color: var(--el-color-danger);
  line-height: 1.5;
}

.upload-file__tip {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin-top: 8px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 1.6;
}

.upload-file__tip strong {
  color: var(--el-color-danger);
  font-weight: 600;
}

.upload-file__item {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
  min-width: 0;
}

.upload-file__name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  color: var(--el-text-color-regular);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.upload-file__actions {
  display: flex;
  flex: none;
  align-items: center;
  gap: 12px;
  white-space: nowrap;
}

:deep(.upload-file-list .el-upload-list__item) {
  position: relative;
  margin-bottom: 10px;
  line-height: 2;
  border: 1px solid #e4e7ed;
}

:deep(.el-upload-list__item-file-name) {
  max-width: 250px;
}

:deep(.upload-file-list .ele-upload-list__item-content) {
  display: flex;
  justify-content: space-between;
  align-items: center;
  color: inherit;
}

:deep(.ele-upload-list__item-content-action .el-link) {
  margin-right: 10px;
}

.file-list-item {
  border: 1px dashed var(--el-border-color-darker);
  border-radius: 8px;
}
</style>
