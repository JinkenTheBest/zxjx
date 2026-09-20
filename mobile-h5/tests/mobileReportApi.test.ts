import { describe, expect, it, vi } from 'vitest'

vi.mock('@/utils/request', () => ({
  request: {
    get: vi.fn(),
    post: vi.fn(),
    upload: vi.fn()
  }
}))

describe('mobile report api', () => {
  it('uses self-owned mobile report endpoints', async () => {
    const { request } = await import('@/utils/request')
    const {
      createMyWorkReport,
      getMyProcessTask,
      getMyProcessTaskPage,
      getMyWorkReport,
      getMyWorkReportPage,
      uploadWorkReportPhoto
    } = await import('@/api/mobileReport')

    const reportPayload = {
      processTaskId: '20',
      reportDate: '2026-07-01',
      workHours: 4.5,
      progressPercent: 60,
      reportContent: '拆检完成',
      problemDesc: '无',
      nextPlan: '试运行',
      attachmentUrls: ['https://files.example/site.jpg'],
      customData: { weather: 'sunny' }
    }
    const file = new File(['photo'], 'site.jpg', { type: 'image/jpeg' })

    await getMyProcessTaskPage({ pageNo: 1, pageSize: 20, status: 'in_progress' })
    await getMyProcessTask(66)
    await createMyWorkReport(reportPayload)
    await getMyWorkReportPage({ pageNo: 1, pageSize: 20 })
    await getMyWorkReport(88)
    await uploadWorkReportPhoto(file)

    expect(request.get).toHaveBeenNthCalledWith(1, {
      url: '/project/mobile/process-task/page',
      params: { pageNo: 1, pageSize: 20, status: 'in_progress' }
    })
    expect(request.get).toHaveBeenNthCalledWith(2, {
      url: '/project/mobile/process-task/get',
      params: { id: 66 }
    })
    expect(request.post).toHaveBeenCalledWith({
      url: '/project/mobile/work-report/create',
      data: reportPayload
    })
    expect(request.get).toHaveBeenNthCalledWith(3, {
      url: '/project/mobile/work-report/page',
      params: { pageNo: 1, pageSize: 20 }
    })
    expect(request.get).toHaveBeenNthCalledWith(4, {
      url: '/project/mobile/work-report/get',
      params: { id: 88 }
    })
    expect(request.upload).toHaveBeenCalledWith({
      url: '/project/mobile/work-report/photo/upload',
      file
    })
  })
})
