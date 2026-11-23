import request from '@/config/axios'

export interface ProjectOutsourcingVendorPageReqVO extends PageParam {
  vendorCode?: string
  name?: string
  status?: 'ACTIVE' | 'DISABLED'
}

export interface ProjectOutsourcingVendorSaveReqVO {
  id?: string
  vendorCode: string
  name: string
  contactName?: string
  contactPhone?: string
  taxNumber?: string
  remark?: string
}

export interface ProjectOutsourcingVendorVO {
  id: string
  vendorCode: string
  vendorName: string
  status: 'ACTIVE' | 'DISABLED'
  contactName?: string
  contactPhone?: string
  taxNumber?: string
  remark?: string
  createTime: string
  updateTime: string
}

export const ProjectOutsourcingVendorApi = {
  getVendorPage: async (params: ProjectOutsourcingVendorPageReqVO) =>
    request.get<PageResult<ProjectOutsourcingVendorVO[]>>({
      url: '/project/outsourcing/vendor/page',
      params
    }),

  getVendor: async (id: string) =>
    request.get<ProjectOutsourcingVendorVO>({
      url: '/project/outsourcing/vendor/get',
      params: { id }
    }),

  createVendor: async (data: ProjectOutsourcingVendorSaveReqVO) =>
    request.post<string>({
      url: '/project/outsourcing/vendor/create',
      data,
      suppressBusinessError: true
    }),

  updateVendor: async (data: ProjectOutsourcingVendorSaveReqVO) =>
    request.put<boolean>({
      url: '/project/outsourcing/vendor/update',
      data,
      suppressBusinessError: true
    }),

  disableVendor: async (id: string, reason: string, requestId: string) =>
    request.post<boolean>({
      url: '/project/outsourcing/vendor/disable',
      params: { id },
      data: { reason, requestId }
    }),

  deleteVendor: async (id: string, reason: string, requestId: string) =>
    request.delete<boolean>({
      url: '/project/outsourcing/vendor/delete',
      params: { id },
      data: { reason, requestId }
    })
}
