import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { defineComponent } from 'vue'
import Vant from 'vant'
import { getMyWorkReport, getMyWorkReportPage } from '@/api/mobileReport'
import { request } from '@/utils/request'
import WorkReportFormPage from '@/views/WorkReportFormPage.vue'
import WorkReportListPage from '@/views/WorkReportListPage.vue'

vi.mock('@/utils/request', () => ({ request: { get: vi.fn(), post: vi.fn(), put: vi.fn() } }))
vi.mock('vue-router', () => ({ useRouter: () => ({ back: vi.fn(), push: vi.fn() }),
  useRoute: () => ({ query: { reportId: '9007199254740993' } }) }))

const global = { plugins: [Vant], stubs: {
  BottomTabs: true, ProjectSelectField: true, FileUploadField: true, CustomFieldsEditor: true, VanNavBar: true,
  VanList: defineComponent({ emits: ['load'], mounted() { this.$emit('load') }, template: '<div><slot /></div>' }),
  VanPullRefresh: { template: '<div><slot /></div>' }
} }

describe('MAT-039 work report response dates', () => {
  beforeEach(() => vi.clearAllMocks())

  it.each([
    [[2026, 8, 31], '2026-08-31'],
    ['2026/08/31', '2026-08-31'],
    [new Date(2026, 7, 31).getTime(), '2026-08-31'],
    [new Date(2026, 7, 31).getTime() / 1000, '2026-08-31'],
    ['', ''],
    [null, ''],
    ['2026-02-30', ''],
    [[2026, 2, 30], ''],
    ['bad-date', '']
  ])('normalizes response date %j without mutating the raw record or IDs', async (raw, expected) => {
    const report = { id: '9007199254740993', processTaskId: '9007199254740994', reportDate: raw }
    vi.mocked(request.get).mockResolvedValueOnce({ list: [report], total: 1 }).mockResolvedValueOnce(report)
    const page = await getMyWorkReportPage({ pageNo: 1, pageSize: 10 })
    const detail = await getMyWorkReport(report.id)
    expect(page.list?.[0].reportDate).toBe(expected)
    expect(detail.reportDate).toBe(expected)
    expect(page.list?.[0].rawReportDate).toBe(raw)
    expect(detail.rawReportDate).toBe(raw)
    expect(detail.reportDate).not.toContain('日期异常')
    expect(detail.id).toBe(report.id)
    expect(detail.processTaskId).toBe(report.processTaskId)
    expect(report.reportDate).toBe(raw)
    expect(request.get).toHaveBeenLastCalledWith({ url: '/project/mobile/work-report/get', params: { id: report.id } })
  })

  it.each([
    [[2026, 8, 31], '2026-08-31', false],
    [new Date(2026, 7, 31).getTime(), '2026-08-31', false],
    ['2026-02-30', '', true], [[2026, 2, 30], '', true], ['bad-date', '', true]
  ])('keeps getDetail editable dates separate from readonly anomaly display for %j', async (raw, expected, invalid) => {
    const report = { id: '9007199254740993', processTaskId: '9007199254740994', projectId: '1',
      projectName: '维修项目', processName: '拆检', reportUserId: '2', reportDeptId: '3', reportDate: raw,
      reportUserName: '王师傅', reportDeptName: '维修部', workHours: '2', progressPercent: '50',
      reportContent: '原有工作记录', status: 'normal' }
    vi.mocked(request.get).mockImplementation(({ url }) => Promise.resolve(
      url.endsWith('/page') ? { list: [report], total: 1 } : url.includes('my-led-simple-list') ? [] : report))
    const detail = await getMyWorkReport(report.id)
    expect(detail.reportDate).toBe(expected)
    expect(detail.rawReportDate).toBe(raw)
    const list = mount(WorkReportListPage, { global })
    const editor = mount(WorkReportFormPage, { global })
    await flushPromises()
    if (invalid) {
      expect(list.get('.report-card').text()).toContain('日期异常')
      expect(editor.get('.failure-card').text()).toContain('日期异常')
      expect(editor.find('.report-form').exists()).toBe(false)
      expect(editor.find('input[type="date"]').exists()).toBe(false)
    } else {
      expect(list.get('.report-card').text()).toContain(expected)
      expect((editor.get('input[type="date"]').element as HTMLInputElement).value).toBe(expected)
      expect(editor.find('.failure-card').exists()).toBe(false)
    }
    expect(request.post).not.toHaveBeenCalled()
    expect(request.put).not.toHaveBeenCalled()
    expect(report.reportDate).toBe(raw)
    list.unmount()
    editor.unmount()
  })
})
