import request from '@/config/axios'

export interface ProjectAttachmentCreateReqVO {
  objectCode: string
  bizId: string | number
  fileName: string
  fileUrl: string
  fileType: string
  fileSize: number
  remark?: string
}

export interface ProjectAttachmentVO {
  projectName?: string
  id: number
  objectCode: string
  bizId: string | number
  projectId: number
  fileName: string
  fileUrl: string
  fileType: string
  fileSize: number
  uploadUserId: number
  uploadUserName?: string
  uploadTime: string | number | number[] | null
  remark?: string
  createTime: string | number | number[] | null
}

export const ProjectAttachmentApi = {
  list: async (objectCode: string, bizId: string | number) => {
    return await request.get<ProjectAttachmentVO[]>({
      url: '/project/attachment/list', params: { objectCode, bizId }
    })
  },

  create: async (data: ProjectAttachmentCreateReqVO) => {
    return await request.post<string | number>({ url: '/project/attachment/create', data })
  },

  delete: async (id: string | number, reason: string) => {
    return await request.delete<boolean>({
      url: '/project/attachment/delete', params: { id, reason }
    })
  }
}
