import { buildSessionHeaders } from './session'

export interface UploadedAttachment {
  name: string
  url: string
}

interface UploadEnvelope {
  code: number
  data?: string
  msg?: string
}

export const uploadAttachment = (
  uploadUrl: string,
  path: string,
  displayName: string,
  formFields: Record<string, string> = {}
): Promise<UploadedAttachment> => new Promise((resolve, reject) => {
  uni.uploadFile({
    url: uploadUrl,
    filePath: path,
    name: 'file',
    header: buildSessionHeaders(),
    formData: formFields,
    success: (response) => {
      if (response.statusCode < 200 || response.statusCode >= 300) {
        reject(new Error(`附件上传：服务响应异常（${response.statusCode}）`))
        return
      }
      try {
        const body = JSON.parse(response.data) as UploadEnvelope
        if (body.code !== 0 || !body.data) {
          reject(new Error(`附件上传：${body.msg || '上传失败'}`))
          return
        }
        resolve({ name: displayName, url: body.data })
      } catch {
        reject(new Error('附件上传：服务返回格式无效'))
      }
    },
    fail: () => reject(new Error('附件上传：网络连接失败，请稍后重试'))
  })
})

export const previewImages = (urls: string[], current?: string): void => {
  if (!urls.length) throw new Error('附件预览：没有可预览的图片')
  uni.previewImage({ urls, current: current || urls[0] })
}

export const previewDocument = (url: string): Promise<void> => new Promise((resolve, reject) => {
  uni.downloadFile({
    url,
    header: buildSessionHeaders(),
    success: (download) => {
      if (download.statusCode !== 200) {
        reject(new Error(`附件预览：下载失败（${download.statusCode}）`))
        return
      }
      uni.openDocument({
        filePath: download.tempFilePath,
        showMenu: true,
        success: () => resolve(),
        fail: () => reject(new Error('附件预览：当前文件格式无法打开'))
      })
    },
    fail: () => reject(new Error('附件预览：网络连接失败，请稍后重试'))
  })
})
