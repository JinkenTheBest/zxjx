<template>
  <main class="page legacy-acceptance-page">
    <van-nav-bar fixed left-arrow title="验收申请" @click-left="goBack(router)" />
    <section class="legacy-acceptance-card" role="status">
      <strong>验收统一从申请发起</strong>
      <p>生产完成后请先提交验收申请，验收人员再在申请中填写验收结果。</p>
      <van-button block type="primary" @click="goToApplication">前往验收申请</van-button>
    </section>
  </main>
</template>

<script setup lang="ts">
import { goBack } from '@/router/goBack'
import { onMounted } from 'vue'
import { useRouter } from 'vue-router'

const router = useRouter()

const goToApplication = () => router.replace({
  path: '/acceptance/application/create'
})

onMounted(goToApplication)
</script>

<style scoped>
.legacy-acceptance-page {
  display: grid;
  place-items: center;
  padding: 72px 16px 24px;
}

.legacy-acceptance-card {
  display: grid;
  gap: 14px;
  width: min(100%, 420px);
  padding: 24px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.legacy-acceptance-card strong {
  color: var(--ui-navy-950);
  font-size: 20px;
}

.legacy-acceptance-card p {
  margin: 0;
  color: var(--ui-text-secondary);
  line-height: 1.7;
}
</style>
