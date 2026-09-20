<script lang="ts" setup>
import { LoginForm } from './components'

defineOptions({ name: 'BrandLogin' })

const appTitle = import.meta.env.VITE_APP_TITLE
</script>

<template>
  <main class="brand-login">
    <section class="brand-login__story" aria-label="平台能力介绍">
      <div class="brand-lockup">
        <img src="/project-mark.svg" alt="" />
        <div>
          <strong>{{ appTitle }}</strong>
          <span>项目经营 · 进度协同 · 质量交付</span>
        </div>
      </div>

      <div class="story-copy">
        <p class="story-copy__eyebrow">MANUFACTURING OPERATIONS</p>
        <h1>让每个项目的关键变化，<br />都清晰可见。</h1>
        <p class="story-copy__lead">
          从合同、计划到生产、成本与交付，把需要关注的风险和下一步工作集中到一处。
        </p>
        <div class="capability-grid">
          <article>
            <Icon icon="ep:data-analysis" :size="24" />
            <strong>经营总览</strong>
            <span>掌握项目进度、回款、成本与风险</span>
          </article>
          <article>
            <Icon icon="ep:connection" :size="24" />
            <strong>过程协同</strong>
            <span>让计划、领料、工序与交付顺畅衔接</span>
          </article>
          <article>
            <Icon icon="ep:circle-check" :size="24" />
            <strong>责任到人</strong>
            <span>待办与异常都有明确负责人和处理方向</span>
          </article>
        </div>
      </div>

      <footer>智造项目全生命周期协同平台</footer>
    </section>

    <section class="brand-login__panel" aria-label="账号登录">
      <div class="mobile-brand">
        <img src="/project-mark.svg" alt="" />
        <strong>{{ appTitle }}</strong>
      </div>
      <div class="panel-content">
        <p class="panel-content__welcome">欢迎回来</p>
        <p class="panel-content__hint">登录后继续处理项目工作</p>
        <LoginForm />
        <p class="panel-content__support">如无法登录，请联系本单位系统管理员协助处理。</p>
      </div>
    </section>
  </main>
</template>

<style lang="scss" scoped>
.brand-login {
  position: relative;
  display: grid;
  min-height: 100%;
  grid-template-columns: minmax(520px, 1.25fr) minmax(420px, 0.75fr);
  overflow: hidden;
  color: #f8f1e5;
  background:
    linear-gradient(rgba(215, 170, 91, 0.04) 1px, transparent 1px),
    linear-gradient(90deg, rgba(215, 170, 91, 0.04) 1px, transparent 1px),
    #0b1512;
  background-size: 42px 42px;

  &__story {
    position: relative;
    display: flex;
    min-height: 100vh;
    flex-direction: column;
    justify-content: space-between;
    padding: clamp(36px, 5vw, 72px);
    overflow: hidden;
    background:
      radial-gradient(circle at 18% 14%, rgba(215, 170, 91, 0.2), transparent 28%),
      radial-gradient(circle at 86% 76%, rgba(67, 132, 108, 0.22), transparent 34%);

    &::after {
      position: absolute;
      right: -18%;
      bottom: -32%;
      width: 620px;
      height: 620px;
      border: 1px solid rgba(215, 170, 91, 0.2);
      border-radius: 50%;
      box-shadow:
        0 0 0 48px rgba(215, 170, 91, 0.025),
        0 0 0 112px rgba(215, 170, 91, 0.018);
      content: '';
      animation: orbit 12s ease-in-out infinite alternate;
    }

    footer {
      position: relative;
      z-index: 1;
      color: rgba(248, 241, 229, 0.54);
      font-size: 13px;
      letter-spacing: 0.12em;
    }
  }

  &__panel {
    position: relative;
    z-index: 2;
    display: flex;
    min-height: 100vh;
    align-items: center;
    justify-content: center;
    padding: 48px clamp(32px, 5vw, 84px);
    color: #1d2b27;
    background: #fffdf8;
    box-shadow: -32px 0 80px rgba(0, 0, 0, 0.18);

    :deep(.login-form h2) { display: none; }
    :deep(.legacy-login-methods) { display: none; }
    :deep(.el-input__wrapper) { min-height: 48px; border-radius: 10px; box-shadow: 0 0 0 1px #ddd5c8 inset; }
    :deep(.el-input__wrapper.is-focus) { box-shadow: 0 0 0 1px #b5873f inset, 0 0 0 4px rgba(215, 170, 91, 0.12); }
    :deep(.el-button--primary) { min-height: 48px; border-radius: 10px; font-weight: 700; letter-spacing: 0.08em; }
  }
}

.brand-lockup {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  gap: 14px;

  img { width: 52px; height: 52px; filter: drop-shadow(0 12px 26px rgba(215, 170, 91, 0.2)); }
  div { display: flex; flex-direction: column; gap: 5px; }
  strong { font-size: 20px; letter-spacing: 0.06em; }
  span { color: rgba(248, 241, 229, 0.58); font-size: 12px; letter-spacing: 0.12em; }
}

.story-copy {
  position: relative;
  z-index: 1;
  max-width: 720px;
  animation: story-in 0.9s cubic-bezier(0.16, 1, 0.3, 1) both;

  h1 {
    margin: 14px 0 20px;
    font-family: "Songti SC", "STSong", serif;
    font-size: clamp(42px, 5vw, 72px);
    font-weight: 600;
    line-height: 1.16;
    letter-spacing: -0.04em;
  }

  &__eyebrow { color: #d7aa5b; font-size: 12px; font-weight: 700; letter-spacing: 0.24em; }
  &__lead { max-width: 570px; color: rgba(248, 241, 229, 0.68); font-size: 16px; line-height: 1.9; }
}

.capability-grid {
  display: grid;
  margin-top: 44px;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;

  article {
    display: flex;
    min-height: 132px;
    flex-direction: column;
    padding: 20px;
    border: 1px solid rgba(215, 170, 91, 0.16);
    border-radius: 16px;
    background: rgba(255, 255, 255, 0.035);
    backdrop-filter: blur(12px);
    transition: 0.3s ease;

    &:hover { border-color: rgba(215, 170, 91, 0.42); background: rgba(215, 170, 91, 0.08); transform: translateY(-5px); }
    .el-icon { color: #d7aa5b; }
    strong { margin-top: 16px; font-size: 15px; }
    span { margin-top: 7px; color: rgba(248, 241, 229, 0.55); font-size: 12px; line-height: 1.55; }
  }
}

.panel-content {
  width: min(100%, 420px);
  animation: panel-in 0.85s 0.12s cubic-bezier(0.16, 1, 0.3, 1) both;

  &__welcome { margin-bottom: 5px; font-family: "Songti SC", "STSong", serif; font-size: 34px; font-weight: 600; }
  &__hint, &__support { color: #75807b; }
  &__hint { margin-bottom: 34px; font-size: 14px; }
  &__support { margin-top: 20px; text-align: center; font-size: 12px; line-height: 1.7; }
}

.mobile-brand { display: none; }

@keyframes story-in {
  from { opacity: 0; transform: translate3d(-24px, 18px, 0); }
  to { opacity: 1; transform: translate3d(0, 0, 0); }
}

@keyframes panel-in {
  from { opacity: 0; transform: translate3d(28px, 0, 0); }
  to { opacity: 1; transform: translate3d(0, 0, 0); }
}

@keyframes orbit { to { transform: translate3d(-24px, -18px, 0) scale(1.04); } }

@media (max-width: 1080px) {
  .brand-login { grid-template-columns: 1fr minmax(400px, 0.9fr); }
  .capability-grid { grid-template-columns: 1fr; }
  .capability-grid article { min-height: auto; }
}

@media (max-width: 760px) {
  .brand-login { display: block; background: #fffdf8; }
  .brand-login__story { display: none; }
  .brand-login__panel {
    min-height: 100vh;
    flex-direction: column;
    align-items: stretch;
    justify-content: flex-start;
    padding: 30px 24px;
    box-shadow: none;
    background: radial-gradient(circle at 80% 2%, rgba(215, 170, 91, 0.15), transparent 28%), #fffdf8;
  }
  .mobile-brand { display: flex; align-items: center; gap: 10px; }
  .mobile-brand img { width: 42px; height: 42px; }
  .panel-content { margin: auto; }
}
</style>
