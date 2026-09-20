import request from '@/config/axios'

export interface ProjectPrintPreviewVO {
  templateId: number
  templateCode: string
  documentType: string
  version: number
  objectCode: string
  bizId: string | number
  fields: Record<string, unknown>
  labels: Record<string, string>
}

export const ProjectPrintApi = {
  preview: async (objectCode: string, bizId: string | number) => {
    return await request.get<ProjectPrintPreviewVO>({
      url: '/project/print-template/preview', params: { objectCode, bizId }
    })
  }
}
