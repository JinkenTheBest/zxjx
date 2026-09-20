import { request } from '@/utils/request'
import { normalizeLongId, type PageParams, type PageResult } from '@/api/mobileReport'

export interface MaterialOption {
  id: string
  materialCode: string
  materialName: string
  referencePrice?: string | null
}

const normalizeMaterial = (item: MaterialOption): MaterialOption => {
  const id = normalizeLongId(item?.id)
  if (!id || !item.materialName) throw new Error('物料信息不完整，请重新加载')
  return { id, materialCode: item.materialCode, materialName: item.materialName, referencePrice: item.referencePrice }
}

export const getMaterialOptions = async (params: PageParams & { materialCode?: string; materialName?: string }) => {
  const page = await request.get<PageResult<MaterialOption>>({
    url: '/project/material/option-page', params
  })
  return { list: (page.list ?? []).map(normalizeMaterial), total: page.total }
}

export const getMaterialOption = async (id: string) => normalizeMaterial(
  await request.get<MaterialOption>({ url: '/project/material/option-get', params: { id } })
)
