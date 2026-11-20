import request from '@/config/axios'

export interface ApplicationProcessConfig {
  id?: string | number
  objectCode: string
  objectName: string
  tableName?: string
  objectType: number
  enableProcess: boolean
  defaultProcessKey?: string
  status: number
  remark?: string
}

export const getApplicationProcessConfig = async (objectCode: string) => {
  let pageNo = 1
  const pageSize = 100
  // The existing endpoint uses a LIKE filter; only accept the exact business object.
  while (true) {
    const page = await request.get<{ list: ApplicationProcessConfig[]; total: number }>({
      url: '/project/object-def/page',
      params: { objectCode, pageNo, pageSize }
    })
    const config = page.list.find((item) => item.objectCode === objectCode)
    if (config || pageNo * pageSize >= page.total) return config
    pageNo += 1
  }
}

export const saveApplicationProcessConfig = async (config: ApplicationProcessConfig) => {
  if (config.id != null) {
    const saved = await request.put<boolean>({
      url: '/project/object-def/update',
      data: config,
      suppressBusinessError: true
    })
    if (saved !== true) throw new Error('审批流程设置未保存，请重试')
    return
  }
  const id = await request.post<string | number>({
    url: '/project/object-def/create',
    data: config,
    suppressBusinessError: true
  })
  if (!/^[1-9]\d*$/.test(String(id ?? ''))) {
    throw new Error('未取得流程设置保存结果，请重新加载后确认')
  }
}
