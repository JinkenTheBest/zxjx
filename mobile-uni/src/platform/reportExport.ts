import type { ReportQuery } from '@/api/report'
import { apiUrl, BusinessRequestError } from './request'
import { buildSessionHeaders, clearSession } from './session'
import { AUTH_ENTRY_PATH, resetTo } from './navigation'

const NODE = '报表导出'
const XLSX_TYPE = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
let exporting = false
let fileSequence = 0

const failure = (message: string, code?: number) => new BusinessRequestError(NODE, message, code)

// 校验传输结果的ZIP目录和Excel必需条目，不解压或重新计算报表内容。
const isWorkbook = (data: unknown): data is ArrayBuffer => {
  if (!(data instanceof ArrayBuffer) || data.byteLength < 22) return false
  const view = new DataView(data), bytes = new Uint8Array(data)
  if (view.getUint32(0, true) !== 0x04034b50) return false
  let end = data.byteLength - 22
  const lower = Math.max(0, end - 65535)
  while (end >= lower && view.getUint32(end, true) !== 0x06054b50) end--
  if (end < lower || end + 22 + view.getUint16(end + 20, true) !== data.byteLength) return false
  let count = view.getUint16(end + 10, true), size = view.getUint32(end + 12, true)
  let offset = view.getUint32(end + 16, true), directoryEnd = end
  if (end >= 20 && view.getUint32(end - 20, true) === 0x07064b50) {
    const read64 = (position: number) => view.getUint32(position, true) + view.getUint32(position + 4, true) * 0x100000000
    const zip64 = read64(end - 12)
    if (!Number.isSafeInteger(zip64) || zip64 + 56 > end - 20 || view.getUint32(zip64, true) !== 0x06064b50) return false
    if (zip64 + 12 + read64(zip64 + 4) !== end - 20) return false
    count = read64(zip64 + 32); size = read64(zip64 + 40); offset = read64(zip64 + 48); directoryEnd = zip64
  }
  if (![count, size, offset].every(Number.isSafeInteger) || !count || offset + size !== directoryEnd) return false
  const names = new Set<string>()
  for (let index = 0; index < count; index++) {
    if (offset + 46 > directoryEnd || view.getUint32(offset, true) !== 0x02014b50) return false
    const length = view.getUint16(offset + 28, true)
    const next = offset + 46 + length + view.getUint16(offset + 30, true) + view.getUint16(offset + 32, true)
    const local = view.getUint32(offset + 42, true)
    if (next > directoryEnd || (local !== 0xffffffff && (local + 30 > offset || view.getUint32(local, true) !== 0x04034b50))) return false
    let name = ''
    for (let position = offset + 46; position < offset + 46 + length; position++) name += String.fromCharCode(bytes[position])
    names.add(name); offset = next
  }
  return offset === directoryEnd && names.has('[Content_Types].xml') && names.has('xl/workbook.xml')
}

const safeFileName = (value: string) => {
  const name = String(value || '经营报表').replace(/\.(xlsx?|csv)$/i, '').replace(/[/\\:*?"<>|\u0000-\u001f]/g, '-').replace(/^\.+/, '').trim().slice(0, 80)
  return `${name || '经营报表'}.xlsx`
}

export const exportProjectReport = async (
  query: ReportQuery,
  fileName: string,
  isCurrent: () => boolean
): Promise<void> => {
  if (exporting) throw failure('请求正在处理中，请勿重复导出')
  const headers = buildSessionHeaders()
  const check = () => {
    if (!isCurrent()) throw failure('页面或权限已变化，本次导出已取消')
    const current = buildSessionHeaders()
    if (!headers.Authorization || current.Authorization !== headers.Authorization || current['tenant-id'] !== headers['tenant-id']) {
      throw failure('登录会话已变化，请重新登录后导出')
    }
  }
  check()
  exporting = true
  try {
    const response = await new Promise<UniApp.RequestSuccessCallbackResult>((resolve, reject) => {
      uni.request({
        url: apiUrl('/project/report/export'), method: 'POST',
        header: { ...headers, 'Content-Type': 'application/json' },
        data: JSON.stringify(query), dataType: 'text', responseType: 'arraybuffer',
        success: resolve,
        fail: () => reject(failure('网络连接失败，请稍后重试'))
      })
    })
    check()
    if (response.statusCode === 401) {
      clearSession()
      try { await resetTo(AUTH_ENTRY_PATH) }
      catch (error) { console.error('报表导出：登录失效后返回入口失败', error) }
      throw failure('登录状态已失效，请重新登录', 401)
    }
    if (response.statusCode !== 200) throw failure(`服务响应异常（${response.statusCode}）`, response.statusCode)
    const contentType = Object.entries(response.header || {}).find(([key]) => key.toLowerCase() === 'content-type')?.[1]
    if (String(contentType || '').toLowerCase().includes('json') || !isWorkbook(response.data)) {
      throw failure('服务未返回有效Excel文件，请重试或联系管理员')
    }
    check()
    const name = safeFileName(fileName)
    // #ifdef H5
    let url = '', anchor: HTMLAnchorElement | undefined
    try {
      url = URL.createObjectURL(new Blob([response.data], { type: XLSX_TYPE }))
      anchor = document.createElement('a'); anchor.href = url; anchor.download = name
      document.body.appendChild(anchor)
      check(); anchor.click()
    } catch (error) {
      if (error instanceof BusinessRequestError) throw error
      throw failure('无法发起文件下载，请检查浏览器下载设置后重试')
    } finally {
      anchor?.remove()
      if (url) setTimeout(() => URL.revokeObjectURL(url), 1000)
    }
    // #endif
    // #ifdef MP-WEIXIN
    const userPath = (uni as typeof uni & { env?: { USER_DATA_PATH?: string } }).env?.USER_DATA_PATH
    if (!userPath) throw failure('当前环境无法保存Excel文件')
    const filePath = `${userPath}/report-${Date.now()}-${++fileSequence}-${name}`
    const files = uni.getFileSystemManager()
    check()
    await new Promise<void>((resolve, reject) => files.writeFile({
      filePath, data: response.data as ArrayBuffer,
      success: () => resolve(), fail: () => reject(failure('Excel文件保存失败，请检查设备空间后重试'))
    }))
    const checkSavedFile = async () => {
      try { check() }
      catch (error) {
        await new Promise<void>((resolve, reject) => files.unlink({
          filePath, success: () => resolve(), fail: () => reject(failure('导出已取消，但本次文件清理失败，请重新打开应用后核对'))
        }))
        throw error
      }
    }
    await checkSavedFile()
    try {
      await new Promise<void>((resolve, reject) => uni.openDocument({
        filePath, fileType: 'xlsx', showMenu: true,
        success: () => resolve(), fail: () => reject(failure('Excel文件已保存，但无法打开，请重试'))
      }))
    } finally {
      await checkSavedFile()
    }
    // #endif
  } catch (error) {
    if (error instanceof BusinessRequestError) throw error
    console.error('报表导出：文件处理失败', error)
    throw failure('文件处理失败，请重试或联系管理员')
  } finally {
    exporting = false
  }
}
