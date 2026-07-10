<template>
  <div :class="prefixCls" class="login-shell">
    <div class="login-layout">
      <aside class="login-brand">
        <div class="brand-heading">
          <div class="brand-mark">项</div>
          <div>
            <span>PROJECT ERP</span>
            <strong>{{ appStore.getTitle }}</strong>
          </div>
        </div>

        <div class="brand-main">
          <div class="brand-kicker">审批 · 成本 · 库存 · AI 风险</div>
          <h1>项目全生命周期审批运营台</h1>
          <p>
            以项目为主线串联费用申请、领料审批、报工进度、成本台账和智能风险洞察，
            为客户演示提供清晰的一屏入口。
          </p>
          <div class="brand-grid">
            <article>
              <span>01</span>
              <strong>BPM 节点审批</strong>
              <small>采购与财务确认在流程内完成</small>
            </article>
            <article>
              <span>02</span>
              <strong>项目成本闭环</strong>
              <small>费用、库存、回款统一追踪</small>
            </article>
            <article>
              <span>03</span>
              <strong>AI 风险洞察</strong>
              <small>规则分析与向量检索预留扩展</small>
            </article>
          </div>
        </div>
      </aside>

      <main class="login-panel">
        <div class="mobile-brand">
          <div class="brand-mark">项</div>
          <strong>{{ appStore.getTitle }}</strong>
        </div>
        <Transition appear enter-active-class="animate__animated animate__fadeInUp">
          <div class="login-card-wrap">
            <LoginForm class="login-card" />
          </div>
        </Transition>
      </main>
    </div>
  </div>
</template>
<script lang="ts" setup>
import { useDesign } from '@/hooks/web/useDesign'
import { useAppStore } from '@/store/modules/app'
import { LoginForm } from './components'

defineOptions({ name: 'Login' })

const appStore = useAppStore()
const { getPrefixCls } = useDesign()
const prefixCls = getPrefixCls('login')
</script>

<style lang="scss" scoped>
$prefix-cls: #{$namespace}-login;

.#{$prefix-cls} {
  min-height: 100%;
  overflow: auto;
  background:
    radial-gradient(circle at 14% 18%, rgba(199, 162, 101, 0.18), transparent 26%),
    linear-gradient(135deg, #ffffff 0%, #fbf7ef 48%, #ffffff 100%);
}

.login-shell {
  color: #172033;
}

.login-layout {
  display: grid;
  grid-template-columns: minmax(480px, 1.05fr) minmax(420px, 0.95fr);
  min-height: 100vh;
}

.login-brand {
  position: relative;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  padding: 42px 52px;
  overflow: hidden;
  background:
    linear-gradient(145deg, rgba(255, 255, 255, 0.94), rgba(247, 239, 225, 0.82)),
    linear-gradient(90deg, rgba(184, 146, 83, 0.18), transparent);
  border-right: 1px solid rgba(184, 146, 83, 0.22);

  &::after {
    position: absolute;
    right: -120px;
    bottom: -120px;
    width: 360px;
    height: 360px;
    border: 1px solid rgba(184, 146, 83, 0.28);
    border-radius: 50%;
    content: '';
  }
}

.brand-heading,
.mobile-brand {
  position: relative;
  z-index: 1;
  display: flex;
  gap: 14px;
  align-items: center;
}

.brand-mark {
  display: flex;
  flex: none;
  align-items: center;
  justify-content: center;
  width: 52px;
  height: 52px;
  font-size: 22px;
  font-weight: 900;
  color: #7c5b28;
  background: linear-gradient(135deg, #fff8e8, #e7c98d);
  border: 1px solid rgba(184, 146, 83, 0.46);
  border-radius: 8px;
  box-shadow: 0 14px 30px rgba(124, 91, 40, 0.14);
}

.brand-heading span {
  display: block;
  margin-bottom: 4px;
  font-size: 12px;
  font-weight: 800;
  color: #9b7433;
}

.brand-heading strong,
.mobile-brand strong {
  font-size: 20px;
  color: #172033;
}

.brand-main {
  position: relative;
  z-index: 1;
  max-width: 620px;
  margin: auto 0;
}

.brand-kicker {
  margin-bottom: 18px;
  font-size: 13px;
  font-weight: 800;
  color: #9b7433;
}

.brand-main h1 {
  max-width: 540px;
  margin: 0;
  font-size: 44px;
  font-weight: 900;
  line-height: 1.12;
  letter-spacing: 0;
}

.brand-main p {
  max-width: 560px;
  margin: 22px 0 0;
  font-size: 16px;
  line-height: 1.8;
  color: #667085;
}

.brand-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
  margin-top: 42px;
}

.brand-grid article {
  padding: 18px;
  background: rgba(255, 255, 255, 0.76);
  border: 1px solid rgba(184, 146, 83, 0.22);
  border-radius: 8px;
  box-shadow: 0 18px 38px rgba(23, 32, 51, 0.05);
}

.brand-grid span {
  font-size: 12px;
  font-weight: 900;
  color: #b89253;
}

.brand-grid strong {
  display: block;
  margin-top: 10px;
  color: #172033;
}

.brand-grid small {
  display: block;
  margin-top: 8px;
  color: #667085;
  line-height: 1.5;
}

.login-panel {
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 36px 52px;
}

.mobile-brand {
  display: none;
  margin-bottom: 32px;
}

.login-card-wrap {
  width: 100%;
  max-width: 470px;
  margin: 0 auto;
  padding: 30px;
  background: rgba(255, 255, 255, 0.92);
  border: 1px solid rgba(184, 146, 83, 0.24);
  border-radius: 8px;
  box-shadow: 0 24px 60px rgba(23, 32, 51, 0.1);
}

.login-card {
  padding: 0;
}

@media (max-width: 1100px) {
  .login-layout {
    grid-template-columns: 1fr;
  }

  .login-brand {
    display: none;
  }

  .login-panel {
    min-height: 100vh;
  }

  .mobile-brand {
    display: flex;
    max-width: 470px;
    width: 100%;
    margin-right: auto;
    margin-left: auto;
  }
}

@media (max-width: 560px) {
  .login-panel {
    padding: 24px 16px;
  }

  .login-card-wrap {
    padding: 22px 16px;
  }
}
</style>

<style lang="scss">
.dark .login-form {
  .el-divider__text {
    background-color: var(--login-bg-color);
  }

  .el-card {
    background-color: var(--login-bg-color);
  }
}
</style>
