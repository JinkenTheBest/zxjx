import request from '@/config/axios'

export interface ProjectMaterialPageReqVO extends PageParam {
  materialCode?: string
  materialName?: string
  specModel?: string
  warningLevel?: string
  status?: number
}

export interface ProjectMaterialSaveReqVO {
  id?: string
  materialCode: string
  materialName: string
  specModel?: string
  unit: string
  safeStock?: string
  maxStock?: string
  currentStock?: string
  availableStock?: string
  referencePrice?: string
  taxRate?: string
  warningLevel?: string
  status: number
  customData?: Record<string, unknown>
}

export interface ProjectMaterialVO extends ProjectMaterialSaveReqVO {
  id: string
  netReferencePrice?: string | null
}

export const ProjectMaterialApi = {
  getMaterialPage: async (params: ProjectMaterialPageReqVO) => {
    return await request.get<PageResult<ProjectMaterialVO[]>>({ url: '/project/material/page', params })
  },

  getMaterial: async (id: string) => {
    return await request.get<ProjectMaterialVO>({ url: '/project/material/get', params: { id } })
  },

  createMaterial: async (data: ProjectMaterialSaveReqVO) => {
    return await request.post<string>({ url: '/project/material/create', data })
  },

  updateMaterial: async (data: ProjectMaterialSaveReqVO) => {
    return await request.put<boolean>({ url: '/project/material/update', data })
  },

  updateSafeStock: (id: string, safeStock: string) => {
    return request.put<boolean>({
      url: '/project/material/update-safe-stock',
      data: { id, safeStock },
      suppressBusinessError: true
    })
  },

  deleteMaterial: async (id: string, reason: string) => {
    return await request.delete<boolean>({
      url: '/project/material/delete',
      params: { id, reason }
    })
  }
}
