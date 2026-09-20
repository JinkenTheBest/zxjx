import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import WorkReportFormPage from '@/views/WorkReportFormPage.vue'

const mocks = vi.hoisted(() => ({
  createMyWorkReport: vi.fn(),
  route: {
    query: {} as Record<string, string | number | undefined>
  },
  router: {
    back: vi.fn(),
    replace: vi.fn()
  },
  showFailToast: vi.fn(),
  showSuccessToast: vi.fn(),
  uploadWorkReportPhoto: vi.fn()
}))

vi.mock('@/api/mobileReport', async () => {
  const actual = await vi.importActual<typeof import('@/api/mobileReport')>('@/api/mobileReport')
  return {
    ...actual,
    createMyWorkReport: mocks.createMyWorkReport,
    uploadWorkReportPhoto: mocks.uploadWorkReportPhoto
  }
})

vi.mock('vue-router', () => ({
  useRoute: () => mocks.route,
  useRouter: () => mocks.router
}))

vi.mock('vant', async () => {
  const actual = await vi.importActual<typeof import('vant')>('vant')
  return {
    ...actual,
    showFailToast: mocks.showFailToast,
    showSuccessToast: mocks.showSuccessToast
  }
})

const buttonStub = {
  emits: ['click'],
  props: ['loading', 'nativeType'],
  template: '<button :type="nativeType || \'button\'" :disabled="loading" @click="$emit(\'click\', $event)"><slot /></button>'
}

const fieldStub = {
  props: ['label', 'modelValue', 'type'],
  emits: ['update:modelValue'],
  methods: {
    emitValue(this: any, event: Event) {
      const value = (event.target as HTMLInputElement | HTMLTextAreaElement).value
      this.$emit('update:modelValue', this.type === 'number' ? Number(value) : value)
    }
  },
  template: `
    <label>
      <span>{{ label }}</span>
      <textarea
        v-if="type === 'textarea'"
        :aria-label="label"
        :value="modelValue"
        @input="emitValue"
      />
      <input
        v-else
        :aria-label="label"
        :type="type || 'text'"
        :value="modelValue"
        @input="emitValue"
      />
    </label>
  `
}

const uploaderStub = {
  props: ['afterRead', 'modelValue'],
  emits: ['update:modelValue'],
  methods: {
    triggerUpload(this: any) {
      const file = new File(['site photo'], 'site.jpg', { type: 'image/jpeg' })
      const item = { file, status: '', message: '' }
      this.$emit('update:modelValue', [...(this.modelValue || []), item])
      return this.afterRead(item)
    }
  },
  template: '<button type="button" data-test="upload-photo" @click="triggerUpload">upload</button>'
}

const mountPage = () =>
  mount(WorkReportFormPage, {
    global: {
      stubs: {
        VanButton: buttonStub,
        VanField: fieldStub,
        VanForm: {
          emits: ['submit'],
          template: '<form @submit.prevent="$emit(\'submit\')"><slot /></form>'
        },
        VanNavBar: { template: '<nav />' },
        VanSlider: { template: '<div />' },
        VanUploader: uploaderStub
      }
    }
  })

const fillValidReport = async (wrapper: ReturnType<typeof mountPage>) => {
  const inputs = wrapper.findAll('input')
  const textareas = wrapper.findAll('textarea')

  await inputs[0].setValue('2026-07-06')
  await inputs[1].setValue('5')
  await inputs[2].setValue('80')
  await textareas[0].setValue('assembly completed')
  await textareas[1].setValue('no blockers')
  await textareas[2].setValue('start inspection')
}

describe('work report upload payload', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.route.query = {
      processTaskId: '66',
      processName: 'Assembly',
      projectName: 'Project Alpha',
      progressPercent: '45'
    }
    mocks.createMyWorkReport.mockResolvedValue(1001)
    mocks.router.replace.mockResolvedValue(undefined)
  })

  it('submits uploaded photo urls with the work report payload', async () => {
    const uploadedUrl = 'https://files.example/work-reports/site.jpg'
    mocks.uploadWorkReportPhoto.mockResolvedValue(uploadedUrl)

    const wrapper = mountPage()

    await wrapper.find('[data-test="upload-photo"]').trigger('click')
    await flushPromises()
    await fillValidReport(wrapper)
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.uploadWorkReportPhoto).toHaveBeenCalledWith(expect.any(File))
    expect(mocks.createMyWorkReport).toHaveBeenCalledWith({
      processTaskId: '66',
      reportDate: '2026-07-06',
      workHours: 5,
      progressPercent: 80,
      reportContent: 'assembly completed',
      problemDesc: 'no blockers',
      nextPlan: 'start inspection',
      attachmentUrls: [uploadedUrl]
    })
    expect(mocks.showSuccessToast).toHaveBeenCalled()
    expect(mocks.router.replace).toHaveBeenCalledWith('/work-reports')
  })

  it('keeps a failed upload visible, blocks submit, and retries the same photo', async () => {
    const uploadedUrl = 'https://files.example/work-reports/retried-site.jpg'
    mocks.uploadWorkReportPhoto
      .mockRejectedValueOnce(new Error('upload failed'))
      .mockResolvedValueOnce(uploadedUrl)

    const wrapper = mountPage()

    await wrapper.find('[data-test="upload-photo"]').trigger('click')
    await flushPromises()
    await fillValidReport(wrapper)
    expect(wrapper.text()).toContain('上传失败')

    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createMyWorkReport).not.toHaveBeenCalled()
    await wrapper.find('[data-testid="photo-retry-1"]').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('已上传')

    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(mocks.createMyWorkReport).toHaveBeenCalledWith(expect.objectContaining({
      processTaskId: '66',
      attachmentUrls: [uploadedUrl]
    }))
  })

  it('submits custom fields without allowing client reporter or department overrides', async () => {
    mocks.uploadWorkReportPhoto.mockResolvedValue('https://files.example/work-reports/site.jpg')

    const wrapper = mountPage()
    await wrapper.find('[data-testid="custom-data-add"]').trigger('click')
    await wrapper.get('input[aria-label="自定义字段名称1"]').setValue('weather')
    await wrapper.get('input[aria-label="自定义字段值1"]').setValue('sunny')
    await fillValidReport(wrapper)
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(wrapper.text()).toContain('报工人和所属部门将使用当前账号信息，无需填写')
    expect(wrapper.find('input[aria-label="报工人"]').exists()).toBe(false)
    expect(wrapper.find('input[aria-label="部门"]').exists()).toBe(false)
    expect(mocks.createMyWorkReport).toHaveBeenCalledWith(expect.objectContaining({
      customData: { weather: 'sunny' },
      attachmentUrls: []
    }))
    expect(mocks.createMyWorkReport.mock.calls[0][0]).not.toHaveProperty('reportUserId')
    expect(mocks.createMyWorkReport.mock.calls[0][0]).not.toHaveProperty('reportDeptId')
  })

  it('locks duplicate submits while the create request is pending', async () => {
    let resolveCreate!: (value: number) => void
    mocks.createMyWorkReport.mockReturnValue(new Promise<number>((resolve) => {
      resolveCreate = resolve
    }))

    const wrapper = mountPage()
    await fillValidReport(wrapper)
    await wrapper.find('form').trigger('submit')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createMyWorkReport).toHaveBeenCalledTimes(1)
    expect(wrapper.find('button.submit-button').element).toHaveProperty('disabled', true)

    resolveCreate(1001)
    await flushPromises()
  })

  it('keeps form values and exposes a server failure for an explicit retry', async () => {
    mocks.createMyWorkReport
      .mockRejectedValueOnce(new Error('报工保存失败'))
      .mockResolvedValueOnce(1001)

    const wrapper = mountPage()
    await fillValidReport(wrapper)
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(wrapper.find('[role="alert"]').text()).toContain('报工保存失败')
    expect(wrapper.findAll('textarea')[0].element).toHaveProperty('value', 'assembly completed')

    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(mocks.createMyWorkReport).toHaveBeenCalledTimes(2)
    expect(mocks.router.replace).toHaveBeenCalledWith('/work-reports')
  })
})
