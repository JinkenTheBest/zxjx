import { request } from '@/utils/request'

import type { PageParams, PageResult } from '@/api/mobileReport'

export interface ProjectOptionQuery extends PageParams {
  id?: string
  keyword?: string
  projectCode?: string
  projectName?: string
}

export interface ProjectOption {
  id: string
  projectCode: string
  projectName: string
}

export const getProjectOptions = (params: ProjectOptionQuery) =>
  request.get<PageResult<ProjectOption>>({
    url: '/project/mobile/project-option/page',
    params
  })

export const getProjectOption = async (id: string) => {
  const page = await getProjectOptions({ pageNo: 1, pageSize: 1, id })
  return page.list?.[0]
}
