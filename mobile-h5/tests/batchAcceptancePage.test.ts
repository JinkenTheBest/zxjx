import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import BatchAcceptancePage from '@/views/BatchAcceptancePage.vue'

const mocks = vi.hoisted(() => ({
  route: { query: { processTaskId: '9007199254740993' } },
  router: { back: vi.fn(), replace: vi.fn() }
}))

vi.mock('vue-router', () => ({
  useRoute: () => mocks.route,
  useRouter: () => mocks.router
}))

describe('BatchAcceptancePage legacy entry', () => {
  beforeEach(() => vi.clearAllMocks())

  it('redirects the old direct acceptance entry to the application flow', async () => {
    const wrapper = mount(BatchAcceptancePage, {
      global: {
        stubs: {
          VanNavBar: { template: '<nav />' },
          VanButton: { template: '<button @click="$emit(\'click\')"><slot /></button>' }
        }
      }
    })
    await flushPromises()

    expect(wrapper.text()).toContain('验收统一从申请发起')
    expect(mocks.router.replace).toHaveBeenCalledWith({
      path: '/acceptance/application/create',
      query: { processTaskId: '9007199254740993' }
    })
  })
})
