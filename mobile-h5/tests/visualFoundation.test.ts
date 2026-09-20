import { mount } from '@vue/test-utils'
import { afterEach, describe, expect, it } from 'vitest'
import { readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

import App from '@/App.vue'
import UiMetricCard from '@/components/ui/UiMetricCard.vue'
import UiStatePanel from '@/components/ui/UiStatePanel.vue'

const mobileH5Root = resolve(dirname(fileURLToPath(import.meta.url)), '..')

describe('mobile visual foundation', () => {
  afterEach(() => {
    document.querySelectorAll('style[data-visual-foundation]').forEach((style) => style.remove())
  })

  it('mounts routed content inside the application shell without changing the main landmark', () => {
    const RoutedPage = { template: '<main class="routed-page">当前页面</main>' }
    const RouterViewStub = {
      setup(_: unknown, context: { slots: { default?: (props: { Component: unknown }) => unknown } }) {
        return () => context.slots.default?.({ Component: RoutedPage })
      }
    }

    const wrapper = mount(App, {
      global: { stubs: { RouterView: RouterViewStub } }
    })

    expect(wrapper.get('[data-app-shell]').classes()).toContain('app-shell')
    expect(wrapper.get('#main-content').element.tagName).toBe('MAIN')
    expect(wrapper.get('#main-content').attributes('role')).toBe('main')
    expect(wrapper.findAll('#main-content')).toHaveLength(1)
  })

  it('defines the approved global tokens, visual state primitives, chart palette and motion hooks', () => {
    const style = document.createElement('style')
    style.dataset.visualFoundation = 'true'
    style.textContent = readFileSync(resolve(mobileH5Root, 'src/styles/theme.css'), 'utf8')
    document.head.appendChild(style)

    const css = style.textContent
    expect(css).toContain('--ui-navy-950: #06244a')
    expect(css).toContain('--ui-blue-600: #2878e8')
    expect(css).toContain('--ui-gold-400: #e6b95c')
    expect(css).toContain('--ui-font-body:')
    expect(css).toContain('--ui-font-number:')
    expect(css).toContain('--ui-chart-blue: #2878e8')
    expect(css).toContain('--ui-chart-gold: #c88a24')
    expect(css).toContain('.ui-metric-card')
    expect(css).toContain('.ui-state-panel')
    expect(css).toContain('.ui-status-tag')
    expect(css).toContain('[data-motion="page-enter"]')
    expect(css).toContain('env(safe-area-inset-bottom)')
  })

  it('keeps motion immediately reducible for reduced-motion users', () => {
    const style = document.createElement('style')
    style.dataset.visualFoundation = 'true'
    style.textContent = readFileSync(resolve(mobileH5Root, 'src/styles/theme.css'), 'utf8')
    document.head.appendChild(style)

    const reducedMotionRule = Array.from(style.sheet?.cssRules || []).find(
      (rule) => rule.type === CSSRule.MEDIA_RULE && rule.cssText.includes('prefers-reduced-motion: reduce')
    ) as CSSMediaRule | undefined

    expect(reducedMotionRule).toBeDefined()
    expect(reducedMotionRule?.cssText).toContain('animation-duration: 0.01ms')
    expect(reducedMotionRule?.cssText).toContain('transition-duration: 0.01ms')
    expect(reducedMotionRule?.cssText).toContain('scroll-behavior: auto')
    expect(reducedMotionRule?.cssText).toContain('[data-motion="page-enter"]')
  })

  it.each([
    ['loading', '读取中'],
    ['empty', '暂无数据'],
    ['error', '读取失败'],
    ['readonly', '仅供查看']
  ] as const)('renders the %s state as a presentational panel', (state, title) => {
    const wrapper = mount(UiStatePanel, {
      props: { state, title, description: '状态说明' },
      slots: { actions: '<button type="button">重试</button>' }
    })

    const panel = wrapper.get('.ui-state-panel')
    expect(panel.attributes('data-state')).toBe(state)
    expect(panel.get('strong').text()).toBe(title)
    expect(panel.get('p').text()).toContain('状态说明')
    expect(panel.get('button').text()).toBe('重试')
    expect(panel.attributes('role')).toBe(state === 'error' ? 'alert' : undefined)
    expect(panel.attributes('aria-busy')).toBe(state === 'loading' ? 'true' : undefined)
  })

  it('renders metric values with an optional unit and trend without owning business state', () => {
    const wrapper = mount(UiMetricCard, {
      props: { label: '我的工序', value: '12', unit: '项', trend: '较昨日 +2' }
    })

    expect(wrapper.get('.ui-metric-card__label').text()).toBe('我的工序')
    expect(wrapper.get('.ui-metric-card__value').text()).toContain('12')
    expect(wrapper.get('.ui-metric-card__unit').text()).toBe('项')
    expect(wrapper.get('.ui-metric-card__trend').text()).toBe('较昨日 +2')
  })
})
