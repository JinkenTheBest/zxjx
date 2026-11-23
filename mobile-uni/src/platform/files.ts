import { buildSessionHeaders } from './session'
import { apiUrl, BusinessRequestError } from './request'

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

const downloadDocument = (url: string): Promise<string> => new Promise((resolve, reject) => {
  uni.downloadFile({
    url,
    header: buildSessionHeaders(),
    success: (download) => {
      if (download.statusCode !== 200) {
        reject(new Error(`附件预览：下载失败（${download.statusCode}）`))
        return
      }
      resolve(download.tempFilePath)
    },
    fail: () => reject(new Error('附件预览：网络连接失败，请稍后重试'))
  })
})

const openDocument = (filePath: string): Promise<void> => new Promise((resolve, reject) => {
  uni.openDocument({
    filePath,
    showMenu: true,
    success: () => resolve(),
    fail: () => reject(new Error('附件预览：当前文件格式无法打开'))
  })
})

// #ifdef H5
const decodeFileName = (value: string): string => {
  try { return decodeURIComponent(value) }
  catch { return value }
}

const getDownloadName = (url: URL, disposition: string): string => {
  const encoded = /(?:^|;)\s*filename\*\s*=\s*UTF-8'[^']*'([^;]+)/i.exec(disposition)?.[1]?.trim()
  const plain = /(?:^|;)\s*filename\s*=\s*(?:"((?:\\.|[^"\\])*)"|([^;]+))/i.exec(disposition)
  const pathName = decodeFileName(url.pathname.split('/').pop() || '')
  const fileName = encoded ? decodeFileName(encoded) : plain?.[1]?.replace(/\\(["\\])/g, '$1') || plain?.[2]?.trim() || pathName
  return fileName.replace(/[/\\:*?"<>|\u0000-\u001f]/g, '-').trim() || '合同附件'
}

export const downloadContractAttachment = async (url: string, isCurrent: () => boolean): Promise<void> => {
  const node = '合同附件下载'
  const headers = buildSessionHeaders()
  if (!headers.Authorization) throw new BusinessRequestError(node, '登录状态已失效，请重新登录', 401)

  let fileUrl: URL
  try { fileUrl = new URL(url, window.location.href) }
  catch { throw new BusinessRequestError(node, '附件地址无效') }
  if (!['http:', 'https:'].includes(fileUrl.protocol)) throw new BusinessRequestError(node, '附件地址无效')
  const apiOrigin = new URL(apiUrl('/infra/file/upload'), window.location.href).origin
  // 对象存储使用已签名地址，登录请求头只传给本系统后端。
  const response = await new Promise<UniApp.RequestSuccessCallbackResult>((resolve, reject) => {
    uni.request({
      url: fileUrl.href,
      method: 'GET',
      header: fileUrl.origin === apiOrigin ? headers : undefined,
      dataType: 'text',
      responseType: 'arraybuffer',
      success: resolve,
      fail: () => reject(new BusinessRequestError(node, '网络连接失败，请稍后重试'))
    })
  })
  if (response.statusCode === 401) throw new BusinessRequestError(node, '登录状态已失效，请重新登录', 401)
  if (response.statusCode !== 200) throw new BusinessRequestError(node, `读取文件失败（${response.statusCode}）`, response.statusCode)
  if (!(response.data instanceof ArrayBuffer)) throw new BusinessRequestError(node, '服务未返回有效的文件内容')
  const currentHeaders = buildSessionHeaders()
  if (!isCurrent() || currentHeaders.Authorization !== headers.Authorization || currentHeaders['tenant-id'] !== headers['tenant-id']) {
    throw new BusinessRequestError(node, '附件或登录会话已变化，请重新打开后下载')
  }

  const disposition = Object.entries(response.header || {}).find(([key]) => key.toLowerCase() === 'content-disposition')?.[1]
  let objectUrl = ''
  let anchor: HTMLAnchorElement | undefined
  try {
    objectUrl = URL.createObjectURL(new Blob([response.data], { type: 'application/octet-stream' }))
    anchor = document.createElement('a')
    anchor.href = objectUrl
    anchor.download = getDownloadName(fileUrl, String(disposition || ''))
    document.body.appendChild(anchor)
    anchor.click()
  } catch {
    throw new BusinessRequestError(node, '无法发起文件下载，请检查浏览器下载设置后重试')
  } finally {
    anchor?.remove()
    if (objectUrl) setTimeout(() => URL.revokeObjectURL(objectUrl), 1000)
  }
}

const getUtf8PreviewUrl = async (filePath: string): Promise<string | undefined> => {
  const bytes = await fetch(filePath).then(response => response.blob()).catch(() => {
    throw new Error('附件预览：读取文本内容失败')
  })
  if (/;\s*charset=/i.test(bytes.type) || typeof TextDecoder === 'undefined') return undefined
  const buffer = await bytes.arrayBuffer().catch(() => {
    throw new Error('附件预览：读取文本内容失败')
  })
  try {
    new TextDecoder('utf-8', { fatal: true }).decode(buffer)
  } catch (reason) {
    if (reason instanceof TypeError) return undefined
    throw new Error('附件预览：解析文本编码失败')
  }
  return URL.createObjectURL(new Blob([bytes], { type: 'text/plain;charset=utf-8' }))
}
// #endif

export const previewDocument = async (url: string, utf8TextPreview = false): Promise<void> => {
  const filePath = await downloadDocument(url)
  // #ifdef H5
  if (utf8TextPreview && /\.txt$/i.test(url.split(/[?#]/, 1)[0])) {
    const previewUrl = await getUtf8PreviewUrl(filePath)
    if (previewUrl) {
      const release = () => URL.revokeObjectURL(previewUrl)
      await openDocument(previewUrl).catch(reason => {
        release()
        throw reason
      })
      // 给新标签页留出加载 Blob 的时间。
      setTimeout(release, 60_000)
      return
    }
  }
  // #endif
  await openDocument(filePath)
}
