import { buildSessionHeaders } from './session'
import { BusinessRequestError } from './request'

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
      let body: UploadEnvelope | undefined
      try {
        body = JSON.parse(response.data) as UploadEnvelope
      } catch {
        // 网关错误可能不是 JSON，下面仍按 HTTP 状态给出原因。
      }
      const status = response.statusCode
      const code = typeof body?.code === 'number' ? body.code : undefined
      if (status === 401 || code === 401) {
        reject(new BusinessRequestError('附件上传', '登录状态已失效，请重新登录', 401))
        return
      }
      const message = typeof body?.msg === 'string' ? body.msg.replace(/^文件上传失败[：:]\s*/, '') : ''
      if (status < 200 || status >= 300) {
        const fallback = status === 413 ? '文件超过服务器允许的大小（413）' : `服务响应异常（${status}）`
        reject(new BusinessRequestError('附件上传', message || fallback, code || status))
        return
      }
      if (code === undefined) {
        reject(new BusinessRequestError('附件上传', '服务返回格式无效'))
        return
      }
      if (code !== 0) {
        reject(new BusinessRequestError('附件上传', message || '上传失败', code))
        return
      }
      const url = body?.data
      if (typeof url !== 'string' || !url.trim()) {
        reject(new BusinessRequestError('附件上传', '服务未返回有效的附件地址'))
        return
      }
      resolve({ name: displayName, url })
    },
    fail: () => reject(new BusinessRequestError('附件上传', '网络连接失败，请稍后重试'))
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
